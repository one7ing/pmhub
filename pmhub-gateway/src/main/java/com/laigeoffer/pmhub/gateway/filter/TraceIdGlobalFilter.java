package com.laigeoffer.pmhub.gateway.filter;

import com.laigeoffer.pmhub.base.core.constant.TraceConstants;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * 网关链路标识过滤器。
 * <p>
 * 优先回填上游 {@code X-Trace-Id}，无则生成；写入请求头透传给下游服务，
 * 同时放进 exchange 属性供访问日志取用、并回写响应头。
 * <p>
 * 这里刻意不使用 MDC：网关是 WebFlux，一次请求会在多个事件循环线程上流转，
 * ThreadLocal 既不能跨线程传递，还容易把 traceId 泄漏给同线程的其它请求。
 * 下游 Servlet 服务的 traceId 由各服务的 TraceIdFilter 从请求头回填 MDC，是可靠的。
 *
 * @author pmhub
 */
@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {

    /** exchange 属性名，访问日志从这里取 traceId */
    public static final String TRACE_ID_ATTR = "pmhub_trace_id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER);
        if (StringUtils.isEmpty(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        final String finalTraceId = traceId;
        exchange.getAttributes().put(TRACE_ID_ATTR, finalTraceId);

        ServerHttpRequest request = exchange.getRequest().mutate()
                .header(TraceConstants.TRACE_ID_HEADER, finalTraceId)
                .build();

        // 响应头回写，便于前端/排障时拿到本次请求的 traceId
        exchange.getResponse().getHeaders().set(TraceConstants.TRACE_ID_HEADER, finalTraceId);

        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        // 最先执行，保证后续链路（含鉴权过滤器日志）都能拿到 traceId
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
