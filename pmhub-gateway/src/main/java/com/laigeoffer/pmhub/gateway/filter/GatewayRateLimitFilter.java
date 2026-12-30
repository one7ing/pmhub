package com.laigeoffer.pmhub.gateway.filter;

import com.alibaba.fastjson2.JSON;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.gateway.config.properties.RateLimitProperties;
import com.laigeoffer.pmhub.gateway.ratelimit.RedisTokenBucketRateLimiter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 网关限流过滤器（Redis 分布式令牌桶）
 *
 * <p>为什么放在网关而不是各业务服务里：限流的价值是「早挡」。请求一旦进了业务服务，
 * 就已经穿过网关、占了 Tomcat 线程、拿到了数据库连接，这时候再拒绝已经把资源消耗完了。
 * 放在网关，恶意流量在第一跳就被挡回，后面的链路一次都不走。</p>
 *
 * <p>桶存在 Redis 里，由 Lua 脚本原子地完成「补充 + 扣减」（见 {@code lua/token_bucket.lua}）。
 * 网关多实例部署时共用同一个桶，阈值才是全局的；单实例时相比进程内计数只多一次同机
 * Redis 往返（亚毫秒），换来的是扩容后限流仍然成立。</p>
 *
 * <p>执行顺序 {@code -300}，排在鉴权过滤器（{@code -200}）之前：
 * 没通过限流的请求不必再去解析 JWT、查一次 Redis。</p>
 *
 * @author canghe
 */
@Component
public class GatewayRateLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GatewayRateLimitFilter.class);

    /**
     * 已经就参数不合法告过警的规则，避免每个请求都刷一条。
     * 用 Set 而不是布尔标志：配置中心可能同时存在多条待修的规则。
     */
    private final Set<String> warnedRules = ConcurrentHashMap.newKeySet();

    @Autowired
    private RateLimitProperties rateLimitProperties;

    @Autowired
    private RedisTokenBucketRateLimiter rateLimiter;

    @Autowired
    private MeterRegistry meterRegistry;

    /**
     * 限流拒绝次数。这个数本身就是"系统压力"的信号：
     * 集中在申报截止日属正常保护，平时就在涨说明阈值低了或有异常调用。
     */
    private Counter rejectedCounter;

    /**
     * Redis 故障导致限流失效的次数。持续增长说明限流器实际没在工作，
     * 需要和数据面告警一起看，避免"以为有保护其实是裸奔"。
     */
    private Counter degradedCounter;

    @PostConstruct
    public void initMetrics() {
        this.rejectedCounter = Counter.builder("pmhub.ratelimit.rejected")
                .description("网关限流拒绝的请求数")
                .register(meterRegistry);
        this.degradedCounter = Counter.builder("pmhub.ratelimit.degraded")
                .description("网关限流因 Redis 故障降级放行的请求数")
                .register(meterRegistry);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!rateLimitProperties.isEnabled()) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getURI().getPath();
        RateLimitProperties.Rule rule = matchRule(path);
        if (rule == null) {
            return chain.filter(exchange);
        }

        // 阈值配错（填 0 或负数）时脚本会除零、每个请求都走一次异常降级，
        // 与其让错误配置在 Redis 里空转，不如直接停用这条规则并提示一次。
        if (rule.getQps() <= 0D || rule.getBurst() <= 0) {
            if (warnedRules.add(rule.getPath())) {
                log.warn("[网关限流]规则参数不合法(qps/burst 必须大于 0)，该规则已停用: path={}, qps={}, burst={}",
                        rule.getPath(), rule.getQps(), rule.getBurst());
            }
            return chain.filter(exchange);
        }

        // 注意这里必须 flatMap：令牌判定是一次网络往返，属于异步结果。
        // 用 map 会得到 Mono<Mono<Void>>，网关不会等内层完成就返回响应。
        return rateLimiter.tryAcquire(rule.getPath(), rule.getBurst(), rule.getQps(),
                        rateLimitProperties.getRedisTimeoutMillis())
                // Redis 客户端把结果回调在它自己的 IO 线程（lettuce-nioEventLoop）上。
                // 如果顺着这个线程继续往下走 filter 链，后面的鉴权过滤器就会在 Lettuce 的
                // IO 线程里发阻塞式 Redis 命令——等于把 Redis 客户端自己的网络线程堵死，
                // 后续所有限流命令跟着排队超时。这里显式切走，让 Lettuce 只负责 IO。
                .publishOn(Schedulers.parallel())
                .flatMap(result -> {
                    if (result.isDegraded() && degradedCounter != null) {
                        degradedCounter.increment();
                    }
                    if (result.isAllowed()) {
                        return chain.filter(exchange);
                    }
                    long retryAfter = result.getRetryAfterSeconds();
                    log.warn("[网关限流]path={}, 规则={}, 阈值={}qps, 剩余令牌={}, 建议{}秒后重试",
                            path, rule.getPath(), rule.getQps(), result.getRemainingTokens(), retryAfter);
                    return tooManyRequests(exchange, retryAfter);
                });
    }

    /**
     * 路径匹配：最长前缀优先。
     * 例如 /project/submit 同时命中 /project/** 和 /**，取更具体的 /project/**。
     */
    private RateLimitProperties.Rule matchRule(String path) {
        RateLimitProperties.Rule matched = null;
        int matchedLength = -1;
        for (RateLimitProperties.Rule rule : rateLimitProperties.getRules()) {
            String prefix = toPrefix(rule.getPath());
            if (prefix == null || !path.startsWith(prefix)) {
                continue;
            }
            if (prefix.length() > matchedLength) {
                matched = rule;
                matchedLength = prefix.length();
            }
        }
        return matched;
    }

    /**
     * 把 "/project/**" 转成 "/project"，把 "/**" 转成 ""（匹配所有）
     */
    private String toPrefix(String pattern) {
        if (pattern == null || pattern.isEmpty()) {
            return null;
        }
        String prefix = pattern;
        if (prefix.endsWith("/**")) {
            prefix = prefix.substring(0, prefix.length() - 3);
        } else if (prefix.endsWith("*")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix;
    }

    /**
     * 429 响应：带上 Retry-After 头，前端可以据此提示「请 N 秒后重试」
     */
    private Mono<Void> tooManyRequests(ServerWebExchange exchange, long retryAfterSeconds) {
        if (rejectedCounter != null) {
            rejectedCounter.increment();
        }
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().add(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        R<?> body = R.fail(HttpStatus.TOO_MANY_REQUESTS.value(),
                "当前访问人数较多，请 " + retryAfterSeconds + " 秒后重试");
        byte[] bytes = JSON.toJSONString(body).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -300;
    }
}
