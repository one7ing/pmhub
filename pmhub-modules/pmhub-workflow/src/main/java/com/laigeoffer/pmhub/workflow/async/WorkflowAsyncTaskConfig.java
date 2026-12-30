package com.laigeoffer.pmhub.workflow.async;

import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.storage.FileStorageProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * workflow 异步任务内核装配：使用 workflow 自己的任务表、结果文件表与线程池。
 *
 * @author pmhub
 */
@Configuration
public class WorkflowAsyncTaskConfig {

    @Bean
    public AsyncTaskEngine workflowAsyncTaskEngine(WorkflowAsyncTaskStore store,
                                                   WorkflowAsyncResultFileStore resultFileStore,
                                                   @Qualifier("workflowIoExecutor") Executor ioExecutor,
                                                   List<AsyncTaskHandler> handlers,
                                                   ProgressReporter progressReporter,
                                                   StringRedisTemplate stringRedisTemplate,
                                                   FileStorageProperties fileStorageProperties) {
        int retentionHours = fileStorageProperties.getResultRetentionHours() == null
                ? 24 : fileStorageProperties.getResultRetentionHours();
        return new AsyncTaskEngine("workflow", store, resultFileStore, ioExecutor,
                handlers, progressReporter, stringRedisTemplate, retentionHours);
    }
}