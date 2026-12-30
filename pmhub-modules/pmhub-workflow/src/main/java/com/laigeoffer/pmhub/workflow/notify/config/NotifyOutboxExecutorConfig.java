package com.laigeoffer.pmhub.workflow.notify.config;

import com.laigeoffer.pmhub.base.core.config.mdc.MdcTaskDecorator;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 通知发送线程池。
 * <p>
 * <b>注意它和立项线程池的分工不一样。</b>
 * 立项那个是"唯一的触发者"，所以它必须够稳；这个只是加速器——
 * 任务已经落在 pmhub_notify_outbox 里，线程池丢了 Job 30 秒后还会再捞，
 * 所以这里丢任务是完全安全的。
 * <p>
 * 为什么需要它：发邮件是慢 IO（SMTP 超时可能 10 秒），一批 30 条串行发要 5 分钟。
 * 4 个线程并发，几十秒就能清空一批。串行也能工作，但会让"积压"看起来像故障。
 *
 * @author pmhub
 */
@Slf4j
@Configuration
public class NotifyOutboxExecutorConfig {

    public static final String BEAN_NAME = "notifyOutboxExecutor";

    @Bean(BEAN_NAME)
    public ThreadPoolTaskExecutor notifyOutboxExecutor(
            @Value("${pmhub.notify.outbox.pool.core-size:2}") int coreSize,
            @Value("${pmhub.notify.outbox.pool.max-size:4}") int maxSize,
            @Value("${pmhub.notify.outbox.pool.queue-capacity:200}") int queueCapacity,
            ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(coreSize);
        executor.setMaxPoolSize(maxSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("notify-outbox-");
        // 子线程继承父线程 MDC（traceId），执行后清理
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        // 队列满了直接丢弃：记录还在库里，Job 下一轮会重新捞到，不存在丢通知
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("[通知] 发送线程池已满，本轮跳过，留给定时任务下一轮处理"));
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness(BEAN_NAME, new ThreadPoolBusinessMeta(
                "通知发送",
                "发件箱里的邮件、企业微信通知并发投递",
                "丢弃本轮，记录仍在库，定时任务 30 秒后重投",
                "审批事件与通知发件箱定时任务"));
        return executor;
    }
}
