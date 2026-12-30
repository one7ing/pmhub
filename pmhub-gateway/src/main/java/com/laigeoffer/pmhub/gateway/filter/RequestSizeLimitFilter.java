package com.laigeoffer.pmhub.gateway.filter;

import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 请求体积与 URL 长度前置校验。
 * <p>
 * 这道闸门防的是「单个报文打爆内存」，与网关是否还有别的过滤器无关，不能因为任何
 * 过滤器被移除而一起删掉。理由有两条，都跟具体实现无关：
 * <ul>
 *     <li>网关转发前如果读不了 body 就没法转发，任何需要查看内容的组件（日志、签名、
 *         脱敏、协议转换）都会把整个 body 聚合进内存。这是 Netty 直接内存，一次请求
 *         要占 2~3 倍请求体大小，几次并发就能把 direct memory 打满，池化的 chunk 在异常
 *         路径上还不归还，之后连 6MB 的响应都转发不了——表现为「大响应全挂、小请求正常」，
 *         只能重启网关恢复。</li>
 *     <li>即使网关一个字都不读，下游每个请求也要把 body 读进堆。不设上限等于把服务端
 *         的堆占用交给调用方决定。</li>
 * </ul>
 * 所以限制放在最前面（order = -400），请求体连读都不读，直接 413 返回。
 * <p>
 * 阈值按内容类型区分，不能一刀切：
 * <ul>
 *     <li>multipart/form-data：材料上传，要能过 50MB 的申报书，给 100MB 余量；</li>
 *     <li>其他（JSON/表单）：业务报文，2MB 已经远超正常请求。</li>
 * </ul>
 */
@Component
public class RequestSizeLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RequestSizeLimitFilter.class);

    /** 普通业务报文上限 2MB */
    private static final long MAX_JSON_BODY = 2L * 1024 * 1024;

    /** 文件上传上限 100MB，与 FileUploadUtils.DEFAULT_MAX_SIZE(50MB) 留一倍余量 */
    private static final long MAX_UPLOAD_BODY = 100L * 1024 * 1024;

    /** 请求行（方法与 URL）上限，超过直接 414，避免 Netty 断连后客户端只看到 connection reset */
    private static final int MAX_URI_LENGTH = 8 * 1024;

    /** 只对可能有请求体的方法做校验，GET/HEAD 不看 Content-Length */
    private static final Set<HttpMethod> BODY_METHODS = new HashSet<>(
            Arrays.asList(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH));

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        // ① URL 过长：10 万字符的 keyword 会让 Netty 抛 TooLongHttpLineException 直接断连，
        //    客户端拿不到任何状态码。先在这里返回 414，问题才定位得到。
        int uriLength = request.getURI().toString().length();
        if (uriLength > MAX_URI_LENGTH) {
            log.warn("[请求体校验] URL 过长被拒绝: length={}, path={}",
                    uriLength, request.getURI().getPath());
            return ServletUtils.webFluxResponseWriter(exchange.getResponse(),
                    HttpStatus.URI_TOO_LONG, "请求参数过长，请缩短筛选条件后重试", HttpStatus.URI_TOO_LONG.value());
        }

        // ② 请求体过大：Content-Length 缺失（chunked）时无法预判大小，只能放行，
        //    由下游服务自身的内存上限兜底。这种请求正常业务代码不会产生。
        HttpMethod method = request.getMethod();
        if (method == null || !BODY_METHODS.contains(method)) {
            return chain.filter(exchange);
        }
        long contentLength = parseContentLength(request.getHeaders().getFirst(HttpHeaders.CONTENT_LENGTH));
        if (contentLength <= 0) {
            return chain.filter(exchange);
        }
        long limit = isMultipart(request) ? MAX_UPLOAD_BODY : MAX_JSON_BODY;
        if (contentLength > limit) {
            log.warn("[请求体校验] 请求体过大被拒绝: {} > {} bytes, path={}, contentType={}",
                    contentLength, limit, request.getURI().getPath(),
                    request.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
            String message = isMultipart(request)
                    ? "上传内容超过 100MB，请压缩后再试"
                    : "请求数据超过 2MB，请减少提交内容";
            // 用 4 参数版本：HTTP 状态码也必须是 413，否则监控看到的仍是 200
            return ServletUtils.webFluxResponseWriter(exchange.getResponse(),
                    HttpStatus.PAYLOAD_TOO_LARGE, message, HttpStatus.PAYLOAD_TOO_LARGE.value());
        }
        return chain.filter(exchange);
    }

    private boolean isMultipart(ServerHttpRequest request) {
        String contentType = request.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
        return contentType != null
                && contentType.toLowerCase().startsWith(MediaType.MULTIPART_FORM_DATA_VALUE);
    }

    private long parseContentLength(String value) {
        if (value == null || value.isEmpty()) {
            return -1L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            // 非法 Content-Length 交给 Netty 处理，这里不重复报错
            return -1L;
        }
    }

    @Override
    public int getOrder() {
        // 排在限流(-300)之前：体积不合法的请求没有资格占用令牌桶
        return -400;
    }
}
