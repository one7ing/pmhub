package com.laigeoffer.pmhub.base.core.progress;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Redis Bitmap 进度实现：位图 key 按处理单元置位，BITCOUNT 取已完成数。
 * <p>
 * Redis 不可用时自动降级到本地内存实现，保证任务本身不因进度统计失败而中断。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class RedisBitmapProgressReporter implements ProgressReporter {

    private static final String KEY_PREFIX = "pmhub:progress:";
    private static final String TOTAL_PREFIX = "pmhub:progress:total:";
    private static final String STAGE_PREFIX = "pmhub:progress:stage:";
    /** 进度 key 保留 25 小时，覆盖默认 24 小时结果保留期 */
    private static final long TTL_SECONDS = 25 * 3600L;

    private final StringRedisTemplate redisTemplate;
    private final LocalProgressReporter fallback = new LocalProgressReporter();

    public RedisBitmapProgressReporter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void init(String taskId, long totalUnits) {
        try {
            redisTemplate.delete(bitmapKey(taskId));
            redisTemplate.opsForValue().set(totalKey(taskId), String.valueOf(Math.max(totalUnits, 0)), TTL_SECONDS, TimeUnit.SECONDS);
            redisTemplate.opsForValue().set(stageKey(taskId), ProgressStage.QUEUED, TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Redis进度初始化失败，降级本地内存: taskId={}, error={}", taskId, e.getMessage());
            fallback.init(taskId, totalUnits);
        }
    }

    @Override
    public void setTotal(String taskId, long totalUnits) {
        try {
            redisTemplate.opsForValue().set(totalKey(taskId), String.valueOf(Math.max(totalUnits, 0)), TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            fallback.setTotal(taskId, totalUnits);
        }
    }

    @Override
    public void mark(String taskId, long index) {
        if (index < 0) {
            return;
        }
        try {
            redisTemplate.opsForValue().setBit(bitmapKey(taskId), index, true);
            redisTemplate.expire(bitmapKey(taskId), TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("Redis进度置位失败，降级本地内存: taskId={}, error={}", taskId, e.getMessage());
            fallback.mark(taskId, index);
        }
    }

    @Override
    public void markRange(String taskId, long start, long count) {
        if (count <= 0) {
            return;
        }
        try {
            for (long i = 0; i < count; i++) {
                long index = start + i;
                if (index >= 0) {
                    redisTemplate.opsForValue().setBit(bitmapKey(taskId), index, true);
                }
            }
            redisTemplate.expire(bitmapKey(taskId), TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("Redis批量进度置位失败，降级本地内存: taskId={}, error={}", taskId, e.getMessage());
            fallback.markRange(taskId, start, count);
        }
    }

    @Override
    public void setStage(String taskId, String stage) {
        try {
            redisTemplate.opsForValue().set(stageKey(taskId), stage == null ? "" : stage, TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            fallback.setStage(taskId, stage);
        }
    }

    @Override
    public ProgressSnapshot snapshot(String taskId) {
        try {
            String stage = redisTemplate.opsForValue().get(stageKey(taskId));
            if (stage == null) {
                ProgressSnapshot local = fallback.snapshot(taskId);
                if (local.getProcessed() > 0 || local.getTotal() > 0 || !ProgressStage.QUEUED.equals(local.getStage())) {
                    return local;
                }
                return LocalProgressReporter.buildSnapshot(0, 0, ProgressStage.QUEUED);
            }
            String totalRaw = redisTemplate.opsForValue().get(totalKey(taskId));
            long total = parseLong(totalRaw);
            Long processed = redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Long>) connection ->
                    connection.bitCount(bitmapKey(taskId).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            long processedCount = processed == null ? 0 : processed;
            if (ProgressStage.DONE.equals(stage)) {
                return LocalProgressReporter.buildSnapshot(Math.max(processedCount, total), total, stage);
            }
            return LocalProgressReporter.buildSnapshot(processedCount, total, stage);
        } catch (Exception e) {
            log.debug("Redis进度读取失败，降级本地内存: taskId={}, error={}", taskId, e.getMessage());
            return fallback.snapshot(taskId);
        }
    }

    @Override
    public void clear(String taskId) {
        try {
            redisTemplate.delete(bitmapKey(taskId));
            redisTemplate.delete(totalKey(taskId));
            redisTemplate.delete(stageKey(taskId));
        } catch (Exception e) {
            log.debug("Redis进度清理失败: taskId={}, error={}", taskId, e.getMessage());
        }
        fallback.clear(taskId);
    }

    private String bitmapKey(String taskId) {
        return KEY_PREFIX + taskId;
    }

    private String totalKey(String taskId) {
        return TOTAL_PREFIX + taskId;
    }

    private String stageKey(String taskId) {
        return STAGE_PREFIX + taskId;
    }

    private long parseLong(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}