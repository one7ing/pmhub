package com.laigeoffer.pmhub.monitor.config;

import com.laigeoffer.pmhub.base.core.config.mdc.MdcTaskDecorator;
import com.laigeoffer.pmhub.base.core.constant.TraceConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 线程池 MDC 上下文传递测试。
 * <p>
 * 覆盖：子线程继承父线程 traceId；子线程执行完清理，不残留到线程复用后的下一次任务。
 */
class MdcTaskDecoratorTest {

    private final MdcTaskDecorator decorator = new MdcTaskDecorator();
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    @AfterEach
    void tearDown() throws InterruptedException {
        MDC.clear();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("子线程能拿到父线程的 traceId")
    void childThreadInheritsTraceId() throws Exception {
        MDC.put(TraceConstants.TRACE_ID_MDC_KEY, "trace-parent-1");
        AtomicReference<String> captured = new AtomicReference<>();

        pool.submit(decorator.decorate(() -> captured.set(MDC.get(TraceConstants.TRACE_ID_MDC_KEY))))
                .get(5, TimeUnit.SECONDS);

        assertEquals("trace-parent-1", captured.get());
    }

    @Test
    @DisplayName("执行结束后子线程 MDC 被清理，不污染后续任务")
    void childThreadCleansUpAfterRun() throws Exception {
        MDC.put(TraceConstants.TRACE_ID_MDC_KEY, "trace-parent-2");
        pool.submit(decorator.decorate(() -> { /* 空任务，仅验证清理 */ })).get(5, TimeUnit.SECONDS);

        AtomicReference<String> leaked = new AtomicReference<>("init");
        pool.submit(() -> leaked.set(MDC.get(TraceConstants.TRACE_ID_MDC_KEY))).get(5, TimeUnit.SECONDS);

        assertNull(leaked.get());
    }

    @Test
    @DisplayName("父线程无 traceId 时子线程也不应有值")
    void childThreadHasNoTraceWhenParentHasNone() throws Exception {
        MDC.clear();
        AtomicReference<String> captured = new AtomicReference<>("init");

        pool.submit(decorator.decorate(() -> captured.set(MDC.get(TraceConstants.TRACE_ID_MDC_KEY))))
                .get(5, TimeUnit.SECONDS);

        assertNull(captured.get());
    }
}
