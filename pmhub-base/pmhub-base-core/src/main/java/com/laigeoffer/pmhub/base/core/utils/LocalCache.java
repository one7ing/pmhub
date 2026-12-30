package com.laigeoffer.pmhub.base.core.utils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 进程内的极简 TTL 缓存。
 * <p>
 * 用途只有一个：挡掉短时间内的重复查询。统计驾驶舱每次切筛选都要打两三个 group by，
 * 用户在几个学院之间来回点，同一份聚合会在一分钟内跑十几遍，而底层数据根本不会变。
 * <p>
 * 为什么不用 Redis：
 * <ul>
 *   <li>驾驶舱是只读聚合，缓存只在"少打几次库"，不需要跨实例共享；</li>
 *   <li>多实例时各缓各的，最坏情况是数据旧 60 秒，这对统计面板完全可接受；</li>
 *   <li>引入 Redis 就得管序列化、命名空间、连接失败降级，为一个 TTL 缓存不值当。</li>
 * </ul>
 * 代价是缓存不进 JVM 堆外，条目数必须可控。统计维度只有「学院 × 年度」的组合，
 * 量级在百以内，所以只做容量上限截断，不做淘汰策略。
 *
 * @author pmhub
 */
public final class LocalCache {

    /** 超过这个条目数就直接清空，防止缓存键无限膨胀（正常业务量下永远到不了） */
    private static final int MAX_SIZE = 2000;

    private static final Map<String, Entry> STORE = new ConcurrentHashMap<>();

    private LocalCache() {
    }

    /**
     * 读缓存，没有或已过期就调 loader 现算并写回。
     * <p>
     * loader 抛异常时不会写缓存，异常原样抛给调用方——
     * 统计查库失败应该让前端看到错误，而不是缓存一个空结果糊弄 60 秒。
     *
     * @param key        缓存键，调用方自己拼好维度
     * @param ttlSeconds 有效期，秒
     * @param loader     真正的查询逻辑
     */
    public static <T> T get(String key, long ttlSeconds, Supplier<T> loader) {
        long now = System.currentTimeMillis();
        Entry cached = STORE.get(key);
        if (cached != null && cached.expireAt > now) {
            // 泛型擦除后强转由调用方保证，键里带了业务前缀，不会串
            @SuppressWarnings("unchecked")
            T value = (T) cached.value;
            return value;
        }

        T value = loader.get();

        if (STORE.size() >= MAX_SIZE) {
            STORE.clear();
        }
        STORE.put(key, new Entry(value, now + ttlSeconds * 1000L));
        return value;
    }

    /**
     * 主动失效。数据发生变更（比如刚审完一单）时可以调，让下次请求现算。
     * 按前缀清，方便"某类数据全失效"。
     */
    public static void evict(String keyPrefix) {
        if (keyPrefix == null || keyPrefix.isEmpty()) {
            STORE.clear();
            return;
        }
        STORE.keySet().removeIf(key -> key.startsWith(keyPrefix));
    }

    private static final class Entry {

        private final Object value;

        private final long expireAt;

        private Entry(Object value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }
}
