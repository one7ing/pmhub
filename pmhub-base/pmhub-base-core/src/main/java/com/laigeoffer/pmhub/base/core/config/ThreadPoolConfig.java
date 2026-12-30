package com.laigeoffer.pmhub.base.core.config;

import com.laigeoffer.pmhub.base.core.config.mdc.MdcTaskDecorator;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import com.laigeoffer.pmhub.base.core.utils.Threads;
import org.apache.commons.lang3.concurrent.BasicThreadFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 线程池配置
 *
 * @author canghe
 **/
@Configuration
public class ThreadPoolConfig {
    // 核心线程池大小
    private int corePoolSize = 50;

    // 最大可创建的线程数
    private int maxPoolSize = 200;

    // 队列最大长度
    private int queueCapacity = 1000;

    // 线程池维护线程所允许的空闲时间
    private int keepAliveSeconds = 300;

    @Bean(name = "threadPoolTaskExecutor")
    public ThreadPoolTaskExecutor threadPoolTaskExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setMaxPoolSize(maxPoolSize);
        executor.setCorePoolSize(corePoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAliveSeconds);
        // 子线程继承父线程 MDC（traceId），执行后清理
        executor.setTaskDecorator(new MdcTaskDecorator());
        // 线程池对拒绝任务(无线程可用)的处理策略
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("threadPoolTaskExecutor", new ThreadPoolBusinessMeta(
                "操作日志记录",
                "操作日志异步落库，避免拖慢接口响应",
                "由提交线程执行（CallerRuns），请求变慢但不丢日志",
                "接口调用后由日志切面提交"));
        return executor;
    }

    /**
     * 执行周期性或定时任务
     */
    @Bean(name = "scheduledExecutorService")
    protected ScheduledExecutorService scheduledExecutorService(ThreadPoolMetricsRegistry registry) {
        registry.registerBusiness("scheduledExecutorService", new ThreadPoolBusinessMeta(
                "周期调度",
                "通用定时/周期任务执行器（框架预留，当前无业务直接使用）",
                "由提交线程执行（CallerRuns）",
                null));
        return new ScheduledThreadPoolExecutor(corePoolSize,
                new BasicThreadFactory.Builder().namingPattern("schedule-pool-%d").daemon(true).build(),
                new ThreadPoolExecutor.CallerRunsPolicy()) {
            @Override
            protected void afterExecute(Runnable r, Throwable t) {
                super.afterExecute(r, t);
                Threads.printException(r, t);
            }
        };
    }
}
