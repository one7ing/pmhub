package com.laigeoffer.pmhub.workflow.apply.landing.config;

import com.laigeoffer.pmhub.base.core.config.mdc.MdcTaskDecorator;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 落地任务投递线程池。
 * <p>
 * 异步投递失败不影响审批结果，投递记录仍在表中，由定时任务继续重试。
 *
 * @author pmhub
 */
@Slf4j
@Configuration
public class LandingDispatchExecutorConfig {

    /** bean 名称，注入时必须使用 @Qualifier 指定 */
    public static final String BEAN_NAME = "landingDispatchExecutor";

    @Bean(BEAN_NAME)
    public ThreadPoolTaskExecutor landingDispatchExecutor(
            @Value("${pmhub.landing-dispatch.pool.core-size:2}") int coreSize,
            @Value("${pmhub.landing-dispatch.pool.max-size:4}") int maxSize,
            @Value("${pmhub.landing-dispatch.pool.queue-capacity:200}") int queueCapacity,
            ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(coreSize);
        executor.setMaxPoolSize(maxSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("landing-dispatch-");
        // 子线程继承 MDC traceId，执行完自动清理
        executor.setTaskDecorator(new MdcTaskDecorator());
        // 停服时等待已提交任务执行完
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        // 队列满时丢弃本次提交，Job 会继续兜底
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("[落地投递] 异步线程池已满，本次提交丢弃，留给定时任务处理"));
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness(BEAN_NAME, new ThreadPoolBusinessMeta(
                "落地任务投递",
                "审批通过后的落地任务异步投递到项目服务",
                "丢弃本次，投递记录留表，定时任务重试",
                "审批终审通过后的落地动作"));
        return executor;
    }
}