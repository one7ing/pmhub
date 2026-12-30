package com.laigeoffer.pmhub.gateway.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ReactiveRedisCallback;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import reactor.core.publisher.Mono;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 分布式令牌桶（Redis + Lua）
 *
 * <p>为什么改成 Redis：原来的桶是进程内的 {@code ConcurrentHashMap}，只在单网关时成立。
 * 一旦网关起两个实例（滚动发布、横向扩容、本地起两个端口做压测），每台机器的桶各自计数，
 * 实际放行量就是「配置值 × 实例数」，限流等于失效。改成 Redis 后所有实例共享一个桶，
 * 阈值才是真正的全局限值。</p>
 *
 * <p>为什么用 Lua 而不是 GET 再 INCR：令牌桶是「读当前令牌 → 按流逝时间补充 → 扣减 → 写回」
 * 四步，任何一步单独拆开都会出现并发窗口。两个请求同时读到 tokens=1，都判断够用，
 * 都扣减，最终放行了 2 个。Lua 脚本在 Redis 里是单线程原子执行的，四步要么全做要么全不做。</p>
 *
 * <p>为什么用 ReactiveStringRedisTemplate：网关是 WebFlux，跑在少量事件循环线程上。
 * 用阻塞的 RedisTemplate 会在事件循环里等网络往返，一个慢 Redis 就能把整个网关的连接数打满。
 * 响应式的连接与命令复用同一套 Netty 事件循环，等待期间线程去处理别的请求。</p>
 *
 * <p>故障策略是 <b>fail-open</b>：Redis 不可用或超时（默认 200ms，可配）时放行请求，
 * 只打日志和埋点。理由是本项目的登录态本身存在 Redis 里，Redis 挂掉时业务请求已经
 * 走不通了，此时再全量返回 429 只是把一个故障放大成两个；而限流的目标是削峰，不是兜底鉴权。</p>
 *
 * @author canghe
 */
@Component
public class RedisTokenBucketRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisTokenBucketRateLimiter.class);

    /**
     * 桶 key 前缀，与其他业务的缓存 key 隔开，便于在 Redis 里单独观察和清理
     */
    private static final String KEY_PREFIX = "pmhub:gateway:ratelimit:";

    /**
     * 每次请求取走的令牌数，网关按「一个请求一个令牌」计数
     */
    private static final String PERMITS_PER_REQUEST = "1";

    /**
     * 脚本在类加载时读入并算出 SHA1，运行时走 EVALSHA：
     * 脚本内容只在第一次传输，之后每次请求只发送 40 字节的摘要
     */
    private static final String SCRIPT_LOCATION = "lua/token_bucket.lua";

    /**
     * 脚本原文。留着它只为一件事：启动时用它做 SCRIPT LOAD 预热
     */
    private static final String SCRIPT_SOURCE = readScriptSource();

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> TOKEN_BUCKET_SCRIPT = buildScript();

    /**
     * Redis 故障告警的节流间隔。Redis 抖动时每个请求都会抛异常，
     * 不限频会把日志刷满、也把排查真正问题的人劝退。
     */
    private static final long WARN_INTERVAL_MILLIS = 5000L;

    /**
     * 预加载脚本允许的等待时间，比正常判定宽松得多，因为它只是一次性成本，
     * 且此时网关还没对外监听，慢一点不会影响任何请求
     */
    private static final long WARM_UP_TIMEOUT_MILLIS = 3000L;

    private final ReactiveStringRedisTemplate redisTemplate;

    /**
     * 上次打印降级日志的时间（毫秒）
     */
    private volatile long lastWarnMillis = 0L;

    public RedisTokenBucketRateLimiter(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 启动时把脚本灌进 Redis 的脚本缓存（SCRIPT LOAD）
     *
     * <p>不预热的话，第一个业务请求要多付两笔一次性开销：Lettuce 建立到 Redis 的连接，
     * 以及 EVALSHA 未命中(NOSCRIPT)后退回 EVAL 把整段脚本文本传过去。冷 JVM 上这两件事
     * 加起来会超过 200ms 的限流超时，结果是网关刚启动的头一批请求全部按降级放行——
     * 限流在最需要它的时候恰好不在。</p>
     *
     * <p>只做 SCRIPT LOAD 就够了：它本身就是一次真实的 Redis 往返，连接和脚本缓存
     * 在同一跳里都热起来，而且不碰任何桶 key，也就不需要事后再去清理。</p>
     *
     * <p>失败只告警不阻断启动：Redis 暂时连不上时，网关仍应能起来并持续重试，
     * 首个请求多走一次脚本文本传输而已。</p>
     */
    @PostConstruct
    public void warmUp() {
        try {
            String sha1 = redisTemplate
                    .execute((ReactiveRedisCallback<String>) connection ->
                            connection.scriptingCommands()
                                    .scriptLoad(ByteBuffer.wrap(SCRIPT_SOURCE.getBytes(StandardCharsets.UTF_8))))
                    .next()
                    .block(Duration.ofMillis(WARM_UP_TIMEOUT_MILLIS));
            log.info("[网关限流]Lua 脚本预加载完成, sha1={}", sha1);
        } catch (Exception e) {
            log.warn("[网关限流]Lua 脚本预加载失败, 首个请求会多一次脚本文本传输, 原因={}", e.toString());
        }
    }

    private static String readScriptSource() {
        ClassPathResource resource = new ClassPathResource(SCRIPT_LOCATION);
        try (InputStream in = resource.getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 脚本是限流的必需品，缺失属于打包错误，启动阶段直接暴露比运行期静默降级好
            throw new IllegalStateException("网关限流脚本缺失: " + SCRIPT_LOCATION, e);
        }
    }

    @SuppressWarnings("rawtypes")
    private static RedisScript<List> buildScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptText(SCRIPT_SOURCE);
        script.setResultType(List.class);
        // 提前算出 SHA1，运行时才能走 EVALSHA 而不是每次传全文
        script.getSha1();
        return script;
    }

    /**
     * 尝试取一个令牌。
     *
     * @param bucketKey     桶标识，同一条限流规则共用一个桶
     * @param burst         桶容量
     * @param qps           每秒补充速率
     * @param timeoutMillis Redis 调用超时，超时按放行处理
     * @return 判定结果；Redis 异常时返回放行结果且 {@code degraded=true}
     */
    public Mono<AcquireResult> tryAcquire(String bucketKey, int burst, double qps, long timeoutMillis) {
        return redisTemplate.execute(TOKEN_BUCKET_SCRIPT,
                        Collections.singletonList(KEY_PREFIX + bucketKey),
                        // 响应式版本的 execute 只收 List 入参，没有阻塞版的 varargs 重载
                        Arrays.asList(String.valueOf(burst), String.valueOf(qps), PERMITS_PER_REQUEST))
                // 脚本只有一条回复，取 first 即结束
                .next()
                .timeout(Duration.ofMillis(timeoutMillis))
                .map(RedisTokenBucketRateLimiter::parse)
                .onErrorResume(e -> Mono.just(degrade(e, bucketKey)));
    }

    private static AcquireResult parse(List<?> reply) {
        if (reply == null || reply.size() < 3) {
            return AcquireResult.allowed(0L, 0L);
        }
        return new AcquireResult(toLong(reply.get(0)) == 1L,
                toLong(reply.get(1)),
                toLong(reply.get(2)),
                false);
    }

    private static long toLong(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /**
     * Redis 抖动时的降级：放行，但把「限流暂时失效」这件事记下来
     */
    private AcquireResult degrade(Throwable e, String bucketKey) {
        long now = System.currentTimeMillis();
        if (now - lastWarnMillis >= WARN_INTERVAL_MILLIS) {
            lastWarnMillis = now;
            log.warn("[网关限流]Redis 不可用，本次放行（限流降级中），桶={}，原因={}",
                    bucketKey, e.toString());
        }
        return AcquireResult.degraded();
    }

    /**
     * 令牌桶判定结果
     */
    public static class AcquireResult {

        /**
         * 是否放行
         */
        private final boolean allowed;

        /**
         * 扣减后剩余令牌数（整数部分），仅用于日志与观测
         */
        private final long remainingTokens;

        /**
         * 被拒绝时距离下一个令牌可用的毫秒数
         */
        private final long retryAfterMillis;

        /**
         * 是否因 Redis 故障降级放行
         */
        private final boolean degraded;

        AcquireResult(boolean allowed, long remainingTokens, long retryAfterMillis, boolean degraded) {
            this.allowed = allowed;
            this.remainingTokens = remainingTokens;
            this.retryAfterMillis = retryAfterMillis;
            this.degraded = degraded;
        }

        static AcquireResult allowed(long remainingTokens, long retryAfterMillis) {
            return new AcquireResult(true, remainingTokens, retryAfterMillis, false);
        }

        static AcquireResult degraded() {
            return new AcquireResult(true, -1L, 0L, true);
        }

        public boolean isAllowed() {
            return allowed;
        }

        public long getRemainingTokens() {
            return remainingTokens;
        }

        public long getRetryAfterMillis() {
            return retryAfterMillis;
        }

        public boolean isDegraded() {
            return degraded;
        }

        /**
         * Retry-After 头只认秒，向上取整且至少 1 秒，避免告诉前端「0 秒后重试」又被拒
         */
        public long getRetryAfterSeconds() {
            if (retryAfterMillis <= 0L) {
                return 1L;
            }
            return Math.max(1L, (retryAfterMillis + 999L) / 1000L);
        }
    }
}
