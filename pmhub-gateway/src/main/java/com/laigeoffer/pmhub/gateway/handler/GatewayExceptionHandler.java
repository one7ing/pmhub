package com.laigeoffer.pmhub.gateway.handler;

import com.laigeoffer.pmhub.base.core.constant.HttpStatus;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 网关统一异常处理
 *
 * @author canghe
 */
@Order(-1)
@Configuration
public class GatewayExceptionHandler implements ErrorWebExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(GatewayExceptionHandler.class);

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex)
    {
        ServerHttpResponse response = exchange.getResponse();

        if (exchange.getResponse().isCommitted())
        {
            return Mono.error(ex);
        }

        String msg;

        // 兜底：任何 JWT 解析/验签异常都应视为"身份无效"，返回 401 让前端走重新登录流程，
        // 而不是当成服务端错误返回 500（真实事故：旧 token 验签失败时页面卡死，怎么刷新都进不去）
        if (ex instanceof JwtException)
        {
            log.warn("[网关异常处理]令牌校验失败,请求路径:{},异常信息:{}", exchange.getRequest().getPath(), ex.getMessage());
            return ServletUtils.webFluxResponseWriter(response, "登录状态已失效，请重新登录", HttpStatus.UNAUTHORIZED);
        }

        if (ex instanceof NotFoundException)
        {
            msg = "服务未找到";
        }
        else if (ex instanceof DataBufferLimitException)
        {
            // 请求/响应体超过编解码器缓冲上限。不转成 413 的话，前端只会看到
            // "内部服务器错误"，运维也分不清是网关 OOM 还是业务服务挂了。
            log.warn("[网关异常处理]请求体超过缓冲上限,请求路径:{}", exchange.getRequest().getPath());
            return ServletUtils.webFluxResponseWriter(response,
                    org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE,
                    "请求数据过大，请减少提交内容", HttpStatus.PAYLOAD_TOO_LARGE);
        }
        else if (ex instanceof OutOfMemoryError)
        {
            // 直接内存打满时网关已经处于"大响应全挂"的半瘫状态，只能重启恢复。
            // 这里至少要给出准确的原因，而不是笼统的 500。
            log.error("[网关异常处理]内存不足,请求路径:{},异常信息:{}", exchange.getRequest().getPath(), ex.getMessage());
            return ServletUtils.webFluxResponseWriter(response,
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "网关资源紧张，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE);
        }
        else if (ex instanceof ResponseStatusException)
        {
            ResponseStatusException responseStatusException = (ResponseStatusException) ex;
            msg = responseStatusException.getMessage();
        }
        else
        {
            msg = "内部服务器错误";
        }

        log.error("[网关异常处理]请求路径:{},异常信息:{}", exchange.getRequest().getPath(), ex.getMessage());

        return ServletUtils.webFluxResponseWriter(response, msg);
    }
}