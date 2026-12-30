package com.laigeoffer.pmhub.project.landing.config;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 落地任务异步执行线程池。
 *
 * @author pmhub
 */
@Configuration
public class LandingTaskExecutorConfig {

    /** 线程池 Bean 名称 */
    public static final String BEAN_NAME = "projectLandingTaskExecutor";

    /**
     * 创建落地任务线程池。
     *
     * @return 线程池
     */
    @Bean(BEAN_NAME)
    public ThreadPoolTaskExecutor projectLandingTaskExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 任务量不大，少量线程足够，主要作用是接收后尽快执行一次
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("project-landing-");
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness(BEAN_NAME, new ThreadPoolBusinessMeta(
                "落地任务执行",
                "落地任务接收后异步执行一次",
                "抛异常（Abort），由定时任务重新拉取",
                "审批通过后的落地任务投递"));
        return executor;
    }
}