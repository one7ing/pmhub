package com.laigeoffer.pmhub.monitor.config;

import com.laigeoffer.pmhub.base.core.config.mdc.MdcTaskDecorator;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 监控聚合专用线程池。
 * <p>
 * 总览并行扇出各实例 / 各业务分组时使用独立线程池，与业务 Tomcat 线程隔离，
 * 单路慢调用不会占满容器线程；拒绝策略由调用方的超时与降级兜底。
 *
 * @author pmhub
 */
@Configuration
public class MonitorExecutorConfig {

    @Bean("monitorAggregatorExecutor")
    public Executor monitorAggregatorExecutor(ThreadPoolMetricsRegistry registry) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(32);
        executor.setThreadNamePrefix("monitor-agg-");
        // 扇出线程继承父线程 MDC（traceId），单次监控请求日志可串联
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        // 登记业务归属，监控页按此展示线程池实际负责的业务
        registry.registerBusiness("monitorAggregatorExecutor", new ThreadPoolBusinessMeta(
                "监控数据聚合",
                "并发拉取各实例健康、指标和线程池数据",
                "由请求线程执行（CallerRuns），不丢弃监控任务",
                "监控总览与服务详情查询"));
        return executor;
    }
}
