package com.laigeoffer.pmhub.monitor.threadpools;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ThreadPoolMetricsRegistry} 单元测试。
 */
class ThreadPoolMetricsRegistryTest {

    @Test
    void shouldExposeBoundedQueueUsageAndKeepCallerRunsBehavior() {
        LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>(2);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS, queue,
                new ThreadPoolExecutor.CallerRunsPolicy());
        queue.offer(() -> { });

        ThreadPoolMetricsRegistry registry = new ThreadPoolMetricsRegistry();
        registry.register("testPool", executor, "COMMON");

        ThreadPoolMetricVO metric = registry.snapshot().stream()
                .filter(item -> "testPool".equals(item.getBeanName()))
                .findFirst()
                .orElse(null);

        assertNotNull(metric);
        assertEquals(1, metric.getCoreSize());
        assertEquals(1, metric.getMaxSize());
        assertEquals(1, metric.getQueueSize());
        assertEquals(2, metric.getQueueCapacity());
        assertEquals(50.0d, metric.getQueueUsagePercent());
        assertEquals("CALLER_RUNS", metric.getRejectionPolicyType());
        assertEquals(0L, metric.getRejectionCount());

        AtomicBoolean executed = new AtomicBoolean(false);
        executor.getRejectedExecutionHandler().rejectedExecution(() -> executed.set(true), executor);

        assertTrue(executed.get(), "计数包装后仍必须执行原 CallerRunsPolicy");
        assertEquals(1L, registry.snapshot().get(0).getRejectionCount());

        registry.register("testPool", executor, "COMMON");
        executor.getRejectedExecutionHandler().rejectedExecution(() -> { }, executor);
        assertEquals(2L, registry.snapshot().get(0).getRejectionCount(), "重复注册不能清空计数器");

        executor.shutdownNow();
    }

    @Test
    void shouldNotFabricateCapacityForUnboundedQueue() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(),
                (r, pool) -> { });

        ThreadPoolMetricsRegistry registry = new ThreadPoolMetricsRegistry();
        registry.register("unboundedPool", executor, "COMMON");

        ThreadPoolMetricVO metric = registry.snapshot().get(0);
        assertEquals(null, metric.getQueueCapacity());
        assertEquals(null, metric.getQueueUsagePercent());
        assertEquals("CUSTOM", metric.getRejectionPolicyType());

        executor.shutdownNow();
    }

    @Test
    void shouldExposeRegisteredBusinessMetaAndKeepNullWhenAbsent() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(4));
        ThreadPoolMetricsRegistry registry = new ThreadPoolMetricsRegistry();
        registry.register("notifyOutboxExecutor", executor, "COMMON");
        registry.register("unknownPool", new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(4)), "COMMON");

        registry.registerBusiness("notifyOutboxExecutor", new ThreadPoolBusinessMeta(
                "通知发送", "发件箱通知并发投递", "丢弃本轮，定时任务重投", "审批事件"));

        ThreadPoolMetricVO registered = registry.snapshot().stream()
                .filter(item -> "notifyOutboxExecutor".equals(item.getBeanName()))
                .findFirst()
                .orElse(null);
        assertEquals("通知发送", registered.getBusinessName());
        assertEquals("发件箱通知并发投递", registered.getResponsibility());
        assertEquals("丢弃本轮，定时任务重投", registered.getImpact());
        assertEquals("审批事件", registered.getTrigger());

        ThreadPoolMetricVO unregistered = registry.snapshot().stream()
                .filter(item -> "unknownPool".equals(item.getBeanName()))
                .findFirst()
                .orElse(null);
        assertEquals(null, unregistered.getBusinessName());
        assertEquals(null, unregistered.getResponsibility());
        assertEquals(null, unregistered.getImpact());
        assertEquals(null, unregistered.getTrigger());

        executor.shutdownNow();
    }
}
