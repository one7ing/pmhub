package com.laigeoffer.pmhub.base.core.config.mdc;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * 线程池 MDC 上下文装饰器。
 * <p>
 * 提交任务的父线程快照 MDC 上下文，子线程执行前回填、执行后清理，
 * 保证异步 / 定时任务日志继承父线程 traceId，且不与其他请求串号。
 *
 * @author pmhub
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> contextMap = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            try {
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                runnable.run();
            } finally {
                if (previous != null) {
                    MDC.setContextMap(previous);
                } else {
                    MDC.clear();
                }
            }
        };
    }
}
