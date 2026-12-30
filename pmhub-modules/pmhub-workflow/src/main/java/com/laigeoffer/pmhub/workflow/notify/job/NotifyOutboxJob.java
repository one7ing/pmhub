package com.laigeoffer.pmhub.workflow.notify.job;

import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 发件箱投递任务。
 * <p>
 * 它只做一件事：把 pmhub_notify_outbox 里到点的记录交付出去。
 * 之所以需要一个"一直盯着"的东西，是因为通知要发给外部系统（邮件服务器、企业微信），
 * 这不是一次调用就能定成败的事——对方限流、超时、重启都可能导致失败。
 * <p>
 * 用 fixedDelay 不用 cron：这是追赶型任务，上一次没跑完不该开下一次。
 * 30 秒的间隔是个折中——比它长，用户收到邮件太晚；比它短，空扫太频繁。
 * <p>
 * 多实例部署时靠 next_time 租约抢占（见 NotifyOutboxMapper#claim），
 * 所以不需要额外的分布式锁。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotifyOutboxJob {

    private final INotifyOutboxService outboxService;

    /**
     * 每 30 秒派发一轮。
     * <p>
     * initialDelay 给 20 秒，是为了等 Nacos 配置、Feign 客户端都初始化完，
     * 避免第一轮扫到记录却连不上用户服务，白白消耗一次重试次数。
     */
    @Scheduled(fixedDelayString = "${pmhub.notify.outbox.interval-ms:30000}", initialDelay = 20_000L)
    public void dispatch() throws Exception {
        try {
            outboxService.dispatch();
        } catch (Exception e) {
            // 保留带 MDC traceId 的业务日志，并继续抛出供监控切面记录失败；Spring 会兜底调度异常，不影响下一轮。
            log.error("[通知] 发件箱投递任务执行异常", e);
            throw e;
        }
    }

    /**
     * 每天凌晨清理已发送的历史记录。
     * <p>
     * 不清理的话这张表只增不减：审批每推进一步就是一条，一年下来几万条，
     * 扫描索引虽然还能命中，但磁盘和备份会慢慢变重。
     */
    @Scheduled(cron = "${pmhub.notify.outbox.cleanup-cron:0 30 3 * * ?}")
    public void cleanup() throws Exception {
        try {
            outboxService.cleanup();
        } catch (Exception e) {
            log.error("[通知] 发件箱清理任务执行异常", e);
            throw e;
        }
    }
}
