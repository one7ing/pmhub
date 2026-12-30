package com.laigeoffer.pmhub.base.core.constant;

/**
 * 链路追踪（MDC）通用常量。
 *
 * @author pmhub
 */
public class TraceConstants {

    /** 透传 traceId 的请求头名称 */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /** 写入 MDC 的键名，对应 logback pattern 中的 %X{traceId} */
    public static final String TRACE_ID_MDC_KEY = "traceId";

    private TraceConstants() {
    }
}
