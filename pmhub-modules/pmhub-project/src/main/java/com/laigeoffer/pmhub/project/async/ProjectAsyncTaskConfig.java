package com.laigeoffer.pmhub.project.async;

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
 * project 异步任务内核装配：使用 project 自己的任务表、结果文件表与线程池。
 *
 * @author pmhub
 */
@Configuration
public class ProjectAsyncTaskConfig {

    @Bean
    public AsyncTaskEngine projectAsyncTaskEngine(ProjectAsyncTaskStore store,
                                                  ProjectAsyncResultFileStore resultFileStore,
                                                  @Qualifier("pmhubIoExecutor") Executor ioExecutor,
                                                  List<AsyncTaskHandler> handlers,
                                                  ProgressReporter progressReporter,
                                                  StringRedisTemplate stringRedisTemplate,
                                                  FileStorageProperties fileStorageProperties) {
        int retentionHours = fileStorageProperties.getResultRetentionHours() == null
                ? 24 : fileStorageProperties.getResultRetentionHours();
        return new AsyncTaskEngine("project", store, resultFileStore, ioExecutor,
                handlers, progressReporter, stringRedisTemplate, retentionHours);
    }
}