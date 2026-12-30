package com.laigeoffer.pmhub.workflow.async;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * workflow 文件导出 IO 线程池。
 *
 * @author pmhub
 */
@Configuration
public class WorkflowAsyncExecutorConfig {

    @Bean("workflowIoExecutor")
    public Executor workflowIoExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("pmhub-workflow-io-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("workflowIoExecutor", new ThreadPoolBusinessMeta(
                "文件导入导出",
                "审批域导出、导入文件的 IO 任务",
                "由提交线程执行（CallerRuns），请求变慢但不丢",
                "审批域异步任务（导出/导入）"));
        return executor;
    }
}