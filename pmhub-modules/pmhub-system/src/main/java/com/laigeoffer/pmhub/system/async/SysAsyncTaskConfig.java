package com.laigeoffer.pmhub.system.async;

import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.storage.FileStorageProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * system 异步任务内核与线程池装配（任务表为 sys_async_task）。
 *
 * @author pmhub
 */
@Configuration
public class SysAsyncTaskConfig {

    @Bean("systemIoExecutor")
    public Executor systemIoExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("pmhub-system-io-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("systemIoExecutor", new ThreadPoolBusinessMeta(
                "文件导入导出",
                "系统管理域异步任务内核的 IO 池",
                "由提交线程执行（CallerRuns），请求变慢但不丢",
                "系统管理域异步任务（导出/导入）"));
        return executor;
    }

    /**
     * 任务中心聚合专用线程池：与业务 IO 线程池隔离，避免远程 Feign 调用相互阻塞。
     */
    @Bean("taskCenterExecutor")
    public Executor taskCenterExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("pmhub-task-center-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("taskCenterExecutor", new ThreadPoolBusinessMeta(
                "任务中心聚合",
                "任务中心汇总远程调用，与业务 IO 池隔离",
                "由提交线程执行（CallerRuns）",
                "任务中心页面查询"));
        return executor;
    }

    @Bean
    public AsyncTaskEngine systemAsyncTaskEngine(SysAsyncTaskStore store,
                                                 SysAsyncResultFileStore resultFileStore,
                                                 @Qualifier("systemIoExecutor") Executor ioExecutor,
                                                 List<AsyncTaskHandler> handlers,
                                                 ProgressReporter progressReporter,
                                                 StringRedisTemplate stringRedisTemplate,
                                                 FileStorageProperties fileStorageProperties) {
        int retentionHours = fileStorageProperties.getResultRetentionHours() == null
                ? 24 : fileStorageProperties.getResultRetentionHours();
        return new AsyncTaskEngine("system", store, resultFileStore, ioExecutor,
                handlers, progressReporter, stringRedisTemplate, retentionHours);
    }
}