package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 文件导入导出 IO 线程池。
 *
 * @author pmhub
 */
@Configuration
public class AsyncTaskExecutorConfig {

    @Bean("pmhubIoExecutor")
    public Executor pmhubIoExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("pmhub-io-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("pmhubIoExecutor", new ThreadPoolBusinessMeta(
                "文件导入导出",
                "项目域导出、导入文件的 IO 任务",
                "由提交线程执行（CallerRuns），请求变慢但不丢",
                "项目域异步任务（导出/导入）"));
        return executor;
    }
}
