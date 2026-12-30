package com.laigeoffer.pmhub.workflow.notify.channel;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 假渠道：把通知打到日志里，不真的发出去。
 * <p>
 * 存在的意义不是"先凑合"，而是<b>把链路的验证和渠道的验证分开</b>：
 * 接真实 SMTP 之前，先把"审批 → 落 outbox → Job 捞起 → 写回状态"这段跑通。
 * 如果链路和渠道一起接，SMTP 配错了会被误判成业务逻辑有问题，排查方向直接跑偏。
 * <p>
 * 换成真实渠道时只要把 {@code pmhub.notify.outbox.channels} 改成 EMAIL，
 * 其他代码一行不用动——这就是策略模式的意义。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class LogNotifyChannel implements NotifyChannel {

    /** 渠道编码。配置里写 LOG 就走这个 */
    public static final String CODE = "LOG";

    /**
     * 故障注入：前 N 次发送强制失败，用来验证退避重试链路。
     * <p>
     * 用"前 N 次必失败"而不是"按概率失败"，是因为测试要可预测——
     * 概率失败跑三次可能一次都不失败，也没法断言"第几次该成功"。
     * 生产环境保持 0 即可。
     */
    @Value("${pmhub.notify.outbox.fake-fail-times:0}")
    private int fakeFailTimes;

    @Override
    public String code() {
        return CODE;
    }

    /**
     * 假渠道按邮箱格式判断，这样能真实走到"没填地址就跳过"的分支。
     * 如果这里永远返回 true，学生没邮箱的场景在测试里就复现不出来。
     */
    @Override
    public boolean addressUsable(String addr) {
        return StringUtils.isNotBlank(addr) && addr.indexOf('@') > 0;
    }

    @Override
    public void send(NotifyOutbox msg) throws Exception {
        int retried = msg.getRetryCount() == null ? 0 : msg.getRetryCount();
        if (fakeFailTimes > 0 && retried < fakeFailTimes) {
            // 故意抛异常，让 Service 去走失败分支
            throw new IllegalStateException("故障注入：本条第 " + (retried + 1) + " 次发送按配置强制失败");
        }
        // 真渠道在这里做 IO，耗时不确定；假渠道只打日志，所以很快
        log.info("[通知-{}] 发给 {} <{}> | {} | {}",
                msg.getChannel(),
                msg.getReceiverName(),
                msg.getReceiverAddr(),
                msg.getTitle(),
                msg.getContent());
    }
}
