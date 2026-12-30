package com.laigeoffer.pmhub.base.core.monitor.thread;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 线程池指标注册表。
 * <p>
 * Bean 后处理器把 Spring 管理的 {@link ThreadPoolExecutor} 注册到这里，
 * 内部监控接口按注册顺序返回实时快照。
 *
 * @author pmhub
 */
@Component
public class ThreadPoolMetricsRegistry {

    private final ConcurrentMap<String, Registration> pools = new ConcurrentHashMap<>();

    /** 线程池业务归属说明，key 为 Bean 名称；在池定义处登记。 */
    private final ConcurrentMap<String, ThreadPoolBusinessMeta> businessMetas = new ConcurrentHashMap<>();

    /**
     * 登记线程池的业务归属说明。
     * <p>
     * 由线程池定义处调用；同一 Bean 重复登记时覆盖为最新说明。
     *
     * @param beanName 线程池 Bean 名称
     * @param meta     业务归属说明
     */
    public void registerBusiness(String beanName, ThreadPoolBusinessMeta meta) {
        if (beanName == null || beanName.isBlank() || meta == null) {
            return;
        }
        businessMetas.put(beanName, meta);
    }

    /**
     * 注册线程池并确保拒绝策略被计数包装。
     * 重复注册同一个 Bean 时保留已有计数器，避免刷新上下文或多次回调导致计数清零。
     */
    public void register(String beanName, ThreadPoolExecutor executor, String poolType) {
        RejectedExecutionHandler current = executor.getRejectedExecutionHandler();
        CountingRejectedExecutionHandler countingHandler;
        RejectedExecutionHandler originalHandler;

        if (current instanceof CountingRejectedExecutionHandler) {
            countingHandler = (CountingRejectedExecutionHandler) current;
            originalHandler = countingHandler.getDelegate();
        } else {
            originalHandler = current;
            countingHandler = new CountingRejectedExecutionHandler(originalHandler);
            executor.setRejectedExecutionHandler(countingHandler);
        }

        pools.put(beanName, new Registration(
                executor,
                countingHandler,
                poolType,
                classifyPolicy(originalHandler),
                originalHandler.getClass().getName()));
    }

    /**
     * 返回当前已注册线程池的指标快照。
     */
    public List<ThreadPoolMetricVO> snapshot() {
        List<ThreadPoolMetricVO> result = new ArrayList<>();
        for (ConcurrentMap.Entry<String, Registration> entry : pools.entrySet()) {
            result.add(toMetric(entry.getKey(), entry.getValue()));
        }
        result.sort((a, b) -> a.getBeanName().compareToIgnoreCase(b.getBeanName()));
        return result;
    }

    private ThreadPoolMetricVO toMetric(String beanName, Registration registration) {
        ThreadPoolExecutor executor = registration.executor;
        ThreadPoolMetricVO metric = new ThreadPoolMetricVO();
        metric.setBeanName(beanName);
        // 业务归属说明随指标一起返回；未登记时保持 null，前端显示“未登记业务归属”
        ThreadPoolBusinessMeta meta = businessMetas.get(beanName);
        if (meta != null) {
            metric.setBusinessName(meta.getBusinessName());
            metric.setResponsibility(meta.getResponsibility());
            metric.setImpact(meta.getImpact());
            metric.setTrigger(meta.getTrigger());
        }
        metric.setPoolType(registration.poolType);
        metric.setCoreSize(executor.getCorePoolSize());
        metric.setMaxSize(executor.getMaximumPoolSize());
        metric.setActiveCount(executor.getActiveCount());
        metric.setPoolSize(executor.getPoolSize());
        metric.setLargestPoolSize(executor.getLargestPoolSize());
        metric.setQueueSize(executor.getQueue().size());
        metric.setQueueRemainingCapacity(executor.getQueue().remainingCapacity());
        metric.setQueueClassName(executor.getQueue().getClass().getName());

        Integer queueCapacity = resolveQueueCapacity(executor);
        metric.setQueueCapacity(queueCapacity);
        if (queueCapacity != null && queueCapacity > 0) {
            metric.setQueueUsagePercent(percent(executor.getQueue().size(), queueCapacity));
        }

        metric.setTaskCount(executor.getTaskCount());
        metric.setCompletedTaskCount(executor.getCompletedTaskCount());
        metric.setRejectionCount(registration.handler.getRejectionCount());
        metric.setRejectionPolicyType(registration.policyType);
        metric.setRejectionPolicyClassName(registration.policyClassName);
        return metric;
    }

    private Integer resolveQueueCapacity(ThreadPoolExecutor executor) {
        if (executor.getQueue() instanceof LinkedBlockingQueue) {
            // LinkedBlockingQueue 的容量 = 当前元素 + 剩余容量；无界队列容量为 Integer.MAX_VALUE。
            int size = executor.getQueue().size();
            int remaining = executor.getQueue().remainingCapacity();
            long capacity = (long) size + remaining;
            if (capacity >= Integer.MAX_VALUE) {
                return null;
            }
            return (int) capacity;
        }
        return null;
    }

    private Double percent(int used, int total) {
        if (total <= 0) {
            return null;
        }
        double value = used * 100.0d / total;
        return Math.round(value * 10.0d) / 10.0d;
    }

    private String classifyPolicy(RejectedExecutionHandler handler) {
        String className = handler.getClass().getName();
        if (className.endsWith("$CallerRunsPolicy")
                || handler instanceof ThreadPoolExecutor.CallerRunsPolicy) {
            return "CALLER_RUNS";
        }
        if (handler instanceof ThreadPoolExecutor.AbortPolicy) {
            return "ABORT";
        }
        if (handler instanceof ThreadPoolExecutor.DiscardPolicy) {
            return "DISCARD";
        }
        if (handler instanceof ThreadPoolExecutor.DiscardOldestPolicy) {
            return "DISCARD_OLDEST";
        }
        return "CUSTOM";
    }

    private static class Registration {
        private final ThreadPoolExecutor executor;
        private final CountingRejectedExecutionHandler handler;
        private final String poolType;
        private final String policyType;
        private final String policyClassName;

        private Registration(ThreadPoolExecutor executor,
                             CountingRejectedExecutionHandler handler,
                             String poolType,
                             String policyType,
                             String policyClassName) {
            this.executor = executor;
            this.handler = handler;
            this.poolType = poolType;
            this.policyType = policyType;
            this.policyClassName = policyClassName;
        }
    }
}
