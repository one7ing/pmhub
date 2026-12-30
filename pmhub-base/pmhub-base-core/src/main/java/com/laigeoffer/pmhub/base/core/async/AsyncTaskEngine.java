package com.laigeoffer.pmhub.base.core.async;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import com.laigeoffer.pmhub.base.core.context.SecurityContextHolder;
import com.laigeoffer.pmhub.base.core.enums.AsyncTaskCategoryEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 异步任务公共内核：统一去重（Redis SETNX 防重复提交 + 唯一索引兜底）、调度、上下文传递、进度、结果销毁与启动恢复。
 * <p>
 * 三服务共用本类实现，各服务通过 SPI 提供自己的任务表存储与结果文件存储。
 *
 * @author pmhub
 */
@Slf4j
public class AsyncTaskEngine {

    private static final String DEDUP_KEY_PREFIX = "pmhub:task:dedup:";
    private static final long DEFAULT_DEDUP_TTL_SECONDS = 30 * 60L;
    private static final int ERROR_MESSAGE_MAX_LENGTH = 2000;
    private static final int MAX_PAGE_SIZE = 200;
    private static final String DUPLICATE_TASK_MESSAGE = "相同任务正在处理中，请稍后查看任务中心";

    private final String source;
    private final AsyncTaskStore store;
    private final AsyncTaskResultFileStore resultFileStore;
    private final Executor executor;
    private final ProgressReporter progressReporter;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, AsyncTaskHandler> handlers = new HashMap<>();
    private final int retentionHours;
    private final long dedupTtlSeconds;

    public AsyncTaskEngine(String source,
                           AsyncTaskStore store,
                           AsyncTaskResultFileStore resultFileStore,
                           Executor executor,
                           List<AsyncTaskHandler> handlerList,
                           ProgressReporter progressReporter,
                           StringRedisTemplate redisTemplate,
                           int retentionHours) {
        this.source = source;
        this.store = store;
        this.resultFileStore = resultFileStore;
        this.executor = executor;
        this.progressReporter = progressReporter;
        this.redisTemplate = redisTemplate;
        this.retentionHours = retentionHours <= 0 ? 24 : retentionHours;
        this.dedupTtlSeconds = DEFAULT_DEDUP_TTL_SECONDS;
        if (handlerList != null) {
            for (AsyncTaskHandler handler : handlerList) {
                if (handler == null || handler.supportedBizTypes() == null) {
                    continue;
                }
                for (String bizType : handler.supportedBizTypes()) {
                    if (StringUtils.isNotBlank(bizType)) {
                        handlers.put(bizType, handler);
                    }
                }
            }
        }
    }

    /**
     * 提交异步任务：Redis SETNX 防重复提交，数据库查询与唯一索引兜底。
     */
    public AsyncTaskRecord submit(AsyncTaskSubmitRequest request) {
        if (request == null || request.getUserId() == null) {
            throw new ServiceException("任务所属用户不能为空");
        }
        if (StringUtils.isBlank(request.getBizType())) {
            throw new ServiceException("任务类型不能为空");
        }
        AsyncTaskHandler handler = handlers.get(request.getBizType());
        if (handler == null) {
            throw new ServiceException("不支持的任务类型：" + request.getBizType());
        }
        Map<String, Object> params = request.getParams() == null ? new HashMap<>() : request.getParams();
        String queryParamsJson = JSON.toJSONString(params);
        String dedupKey = buildDedupKey(request.getUserId(), request.getBizType(), params);
        String taskId = UUID.randomUUID().toString().replace("-", "");
        String redisKey = DEDUP_KEY_PREFIX + dedupKey;
        // Redis 抢到防重占位或不可用降级时继续；明确重复时方法内直接抛出重复提交异常
        boolean redisAcquired = tryAcquireDedup(redisKey, taskId, request.getBizType());

        // 构造待插入的任务记录
        Date now = new Date();
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId(taskId);
        record.setUserId(request.getUserId());
        record.setProjectId(request.getProjectId());
        record.setBizType(request.getBizType());
        record.setTaskName(StringUtils.isBlank(request.getTaskName()) ? request.getBizType() : request.getTaskName());
        record.setStatus(AsyncTaskStatusEnum.PENDING.name());
        record.setTotalCount(0);
        record.setSuccessCount(0);
        record.setFailCount(0);
        record.setQueryParams(queryParamsJson);
        record.setDedupKey(dedupKey);
        record.setDestroyed(0);
        record.setDeleted(0);
        record.setCreateBy(request.getUsername());
        record.setCreateTime(now);
        record.setUpdateBy(request.getUsername());
        record.setUpdateTime(now);

        try {
            // 写入任务记录，终态前由 dedup_key 唯一索引保证不会重复
            store.insert(record);
        } catch (DuplicateKeyException duplicate) {
            // Redis 漏拦截或并发竞争时由唯一索引兜底，按重复提交拒绝
            log.info("异步任务重复提交命中唯一索引: bizType={}, dedupKey={}", request.getBizType(), dedupKey);
            if (redisAcquired) {
                releaseDedup(redisKey);
            }
            throw new ServiceException(DUPLICATE_TASK_MESSAGE);
        } catch (ServiceException e) {
            // 数据库查到运行中任务，释放本次占位后抛出重复提交提示
            if (redisAcquired) {
                releaseDedup(redisKey);
            }
            throw e;
        } catch (Exception e) {
            // 落库或查库异常：释放 Redis 占位，返回统一失败提示
            log.error("异步任务落库失败: bizType={}", request.getBizType(), e);
            if (redisAcquired) {
                releaseDedup(redisKey);
            }
            throw new ServiceException("任务创建失败，请稍后重试");
        }

        progressReporter.init(taskId, 0);
        progressReporter.setStage(taskId, ProgressStage.QUEUED);
        Map<String, Object> securitySnapshot = new HashMap<>(SecurityContextHolder.getLocalMap());
        Map<String, String> mdcSnapshot = MDC.getCopyOfContextMap();
        try {
            executor.execute(() -> runTask(record, handler, securitySnapshot, mdcSnapshot));
        } catch (Exception e) {
            log.error("异步任务调度失败: taskId={}", taskId, e);
            Date finish = new Date();
            store.finish(taskId, AsyncTaskStatusEnum.FAILED.name(), 0, 0, 0,
                    null, null, "任务调度失败，请稍后重试", null, finish);
            if (redisAcquired) {
                releaseDedup(redisKey);
            }
            progressReporter.setStage(taskId, ProgressStage.FAILED);
            throw new ServiceException("任务调度失败，请稍后重试");
        }
        record.setReused(false);
        return record;
    }

    /**
     * 执行任务：恢复登录态与 MDC、状态流转、进度收尾、终态释放 dedup_key。
     */
    private void runTask(AsyncTaskRecord record, AsyncTaskHandler handler,
                         Map<String, Object> securitySnapshot, Map<String, String> mdcSnapshot) {
        String taskId = record.getId();
        String redisKey = record.getDedupKey() == null ? null : DEDUP_KEY_PREFIX + record.getDedupKey();
        SecurityContextHolder.setLocalMap(securitySnapshot == null ? new HashMap<>() : new HashMap<>(securitySnapshot));
        if (mdcSnapshot != null) {
            MDC.setContextMap(mdcSnapshot);
        }
        try {
            boolean started = store.markRunning(taskId, new Date());
            if (!started) {
                return;
            }
            progressReporter.setStage(taskId, ProgressStage.PROCESSING);
            AsyncTaskContext context = buildContext(record);
            AsyncTaskExecutionResult result = handler.execute(context);
            if (result == null) {
                result = new AsyncTaskExecutionResult(0, 0, 0, null, null, null);
            }
            int total = result.getTotalCount();
            int success = result.getSuccessCount();
            int fail = result.getFailCount();
            String status = resolveFinalStatus(result, success, fail);
            String downloadFileId = StringUtils.isNotBlank(result.getResultFileId())
                    ? result.getResultFileId() : result.getErrorFileId();
            String errorMessage = result.getErrorMessage();
            if (StringUtils.isBlank(errorMessage) && fail > 0) {
                errorMessage = fail + " 行处理失败，请下载错误报告";
            }
            Date finish = new Date();
            Date expire = StringUtils.isBlank(downloadFileId) ? null : plusHours(finish, retentionHours);
            store.finish(taskId, status, total, success, fail,
                    result.getResultFileId(), result.getErrorFileId(),
                    truncate(errorMessage), expire, finish);
            if (total > 0) {
                progressReporter.setTotal(taskId, total);
            }
            progressReporter.setStage(taskId, AsyncTaskStatusEnum.FAILED.name().equals(status)
                    ? ProgressStage.FAILED : ProgressStage.DONE);
        } catch (Exception e) {
            log.error("异步任务执行失败, taskId={}, bizType={}", taskId, record.getBizType(), e);
            String message = StringUtils.isBlank(e.getMessage()) ? "任务执行失败" : e.getMessage();
            store.finish(taskId, AsyncTaskStatusEnum.FAILED.name(), 0, 0, 0,
                    null, null, truncate(message), null, new Date());
            progressReporter.setStage(taskId, ProgressStage.FAILED);
        } finally {
            if (redisKey != null) {
                releaseDedup(redisKey);
            }
            SecurityContextHolder.remove();
            MDC.clear();
        }
    }

    private AsyncTaskContext buildContext(AsyncTaskRecord record) {
        AsyncTaskContext context = new AsyncTaskContext();
        context.setTaskId(record.getId());
        context.setUserId(record.getUserId());
        context.setUsername(record.getCreateBy());
        context.setProjectId(record.getProjectId());
        context.setBizType(record.getBizType());
        context.setTaskName(record.getTaskName());
        context.setProgressReporter(progressReporter);
        Map<String, Object> params = new HashMap<>();
        if (StringUtils.isNotBlank(record.getQueryParams())) {
            try {
                Map<String, Object> parsed = JSON.parseObject(record.getQueryParams());
                if (parsed != null) {
                    params = parsed;
                }
            } catch (Exception e) {
                log.warn("解析任务参数失败，按空参数执行: taskId={}", record.getId());
            }
        }
        context.setParams(params);
        return context;
    }

    private String resolveFinalStatus(AsyncTaskExecutionResult result, int success, int fail) {
        if (StringUtils.isNotBlank(result.getFinalStatus())) {
            AsyncTaskStatusEnum forced = AsyncTaskStatusEnum.fromName(result.getFinalStatus());
            if (forced != null) {
                return forced.name();
            }
        }
        if (fail > 0 && success > 0) {
            return AsyncTaskStatusEnum.PARTIAL.name();
        }
        if (fail > 0) {
            return AsyncTaskStatusEnum.FAILED.name();
        }
        return AsyncTaskStatusEnum.SUCCESS.name();
    }

    /**
     * 跨服务内部接口：按用户与筛选条件分页，返回统一任务中心结构并附加进度。
     */
    public com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage innerPage(
            com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery query) {
        if (query == null || query.getUserId() == null) {
            throw new ServiceException("查询用户不能为空");
        }
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        String bizType = StringUtils.isBlank(query.getBizType()) ? null : query.getBizType().trim();
        List<String> bizTypes = null;
        if (bizType == null && StringUtils.isNotBlank(query.getCategory())) {
            AsyncTaskCategoryEnum category = AsyncTaskCategoryEnum.fromCode(query.getCategory());
            if (category == null || category.getBizTypes().isEmpty()) {
                if (category == AsyncTaskCategoryEnum.OTHER) {
                    // OTHER 不在任务中心标准分类中，按无匹配返回空页
                    return new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage(new ArrayList<>(), 0);
                }
                return new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage(new ArrayList<>(), 0);
            }
            bizTypes = category.getBizTypes();
        }
        String status = StringUtils.isBlank(query.getStatus()) ? null : query.getStatus().trim().toUpperCase();
        AsyncTaskRecordPage page = store.page(query.getUserId(), pageNum, pageSize, bizType, bizTypes, status);
        List<com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem> items = new ArrayList<>();
        for (AsyncTaskRecord record : page.getRecords()) {
            items.add(toInnerItem(record));
        }
        return new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage(items, page.getTotal());
    }

    /**
     * 把任务记录转换为任务中心展示项。
     */
    public com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem toInnerItem(AsyncTaskRecord record) {
        com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem item =
                new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem();
        item.setId(record.getId());
        item.setSource(source);
        AsyncTaskCategoryEnum category = AsyncTaskCategoryEnum.fromBizType(record.getBizType());
        item.setCategory(category.getCode());
        item.setCategoryName(category.getCategoryName());
        item.setBizType(record.getBizType());
        item.setTaskName(record.getTaskName());
        item.setStatus(record.getStatus());
        item.setStatusName(AsyncTaskStatusEnum.statusNameOf(record.getStatus()));
        item.setTotalCount(record.getTotalCount());
        item.setSuccessCount(record.getSuccessCount());
        item.setFailCount(record.getFailCount());
        item.setErrorMessage(record.getErrorMessage());
        item.setCreateTime(record.getCreateTime());
        item.setFinishTime(record.getFinishTime());
        item.setResultExpireTime(record.getResultExpireTime());
        item.setDestroyed(record.getDestroyed());
        AsyncTaskStatusEnum statusEnum = AsyncTaskStatusEnum.fromName(record.getStatus());
        item.setCanDelete(statusEnum != null && statusEnum.isTerminal());
        item.setProgress(progressReporter.snapshot(record.getId()));
        return item;
    }

    /**
     * 当前用户任务汇总：按分类统计数量。
     */
    public com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary summary(Long userId) {
        if (userId == null) {
            throw new ServiceException("用户ID不能为空");
        }
        Map<String, com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat> statMap =
                new java.util.LinkedHashMap<>();
        for (AsyncTaskCategoryEnum category : AsyncTaskCategoryEnum.values()) {
            if (category == AsyncTaskCategoryEnum.OTHER) {
                continue;
            }
            com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat stat =
                    new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat();
            stat.setCategory(category.getCode());
            stat.setCategoryName(category.getCategoryName());
            statMap.put(category.getCode(), stat);
        }
        long total = 0;
        long running = 0;
        long success = 0;
        long failed = 0;
        List<AsyncTaskRecord> records = store.listByUser(userId);
        for (AsyncTaskRecord record : records) {
            total++;
            AsyncTaskStatusEnum status = AsyncTaskStatusEnum.fromName(record.getStatus());
            boolean isRunning = status == AsyncTaskStatusEnum.PENDING || status == AsyncTaskStatusEnum.RUNNING;
            boolean isFailed = status == AsyncTaskStatusEnum.FAILED;
            boolean isSuccess = status == AsyncTaskStatusEnum.SUCCESS || status == AsyncTaskStatusEnum.PARTIAL;
            if (isRunning) {
                running++;
            } else if (isFailed) {
                failed++;
            } else if (isSuccess) {
                success++;
            }
            AsyncTaskCategoryEnum category = AsyncTaskCategoryEnum.fromBizType(record.getBizType());
            com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat stat = statMap.get(category.getCode());
            if (stat == null) {
                stat = new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat();
                stat.setCategory(category.getCode());
                stat.setCategoryName(category.getCategoryName());
                statMap.put(category.getCode(), stat);
            }
            stat.setTotal(stat.getTotal() + 1);
            if (isRunning) {
                stat.setRunning(stat.getRunning() + 1);
            } else if (isFailed) {
                stat.setFailed(stat.getFailed() + 1);
            } else if (isSuccess) {
                stat.setSuccess(stat.getSuccess() + 1);
            }
        }
        com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary summary =
                new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary();
        summary.setTotal(total);
        summary.setRunning(running);
        summary.setSuccess(success);
        summary.setFailed(failed);
        summary.setByCategory(new ArrayList<>(statMap.values()));
        return summary;
    }

    /**
     * 打开本人可下载结果，校验归属、状态、过期与销毁状态。
     */
    public AsyncResultFileHandle openResult(String taskId, Long userId) {
        AsyncTaskRecord record = requireOwned(taskId, userId);
        AsyncTaskStatusEnum status = AsyncTaskStatusEnum.fromName(record.getStatus());
        String fileId = StringUtils.isNotBlank(record.getResultFileId())
                ? record.getResultFileId() : record.getErrorFileId();
        boolean downloadable = status == AsyncTaskStatusEnum.SUCCESS
                || status == AsyncTaskStatusEnum.PARTIAL
                || (status == AsyncTaskStatusEnum.FAILED && StringUtils.isNotBlank(fileId));
        if (!downloadable) {
            throw new ServiceException("任务尚未生成可下载结果");
        }
        if (record.getDestroyed() != null && record.getDestroyed() == 1) {
            throw new ServiceException("结果文件已被下载或已过期，请重新发起");
        }
        if (record.getResultExpireTime() != null && record.getResultExpireTime().before(new Date())) {
            destroyRecord(record);
            throw new ServiceException("结果文件已超过保留期，请重新发起导出");
        }
        if (StringUtils.isBlank(fileId)) {
            throw new ServiceException("结果文件不存在，请重新发起导出");
        }
        try {
            return resultFileStore.open(fileId);
        } catch (ServiceException e) {
            destroyRecord(record);
            throw new ServiceException("结果文件已被清理，请重新发起导出");
        } catch (Exception e) {
            destroyRecord(record);
            throw new ServiceException("结果文件不存在，请重新发起导出");
        }
    }

    /**
     * 下载成功后销毁结果文件并清理进度 key。
     */
    public void destroyAfterDownload(String taskId) {
        AsyncTaskRecord record = store.findById(taskId);
        if (record == null) {
            return;
        }
        destroyRecord(record);
    }

    /**
     * 清理过期终态任务的结果文件。
     */
    public int cleanExpiredResults() {
        List<AsyncTaskRecord> expired = store.listExpired(new Date());
        int count = 0;
        for (AsyncTaskRecord record : expired) {
            try {
                destroyRecord(record);
                count++;
            } catch (Exception e) {
                log.warn("清理过期异步结果失败, source={}, taskId={}", source, record.getId(), e);
            }
        }
        return count;
    }

    /**
     * 启动恢复：把中断在 RUNNING 的任务标记失败并释放 Redis 去重键。
     */
    public int recoverOnStartup() {
        Date now = new Date();
        List<AsyncTaskRecord> recovered = store.recoverStuckRunning(now, "服务重启导致任务中断，请重新发起");
        if (recovered == null || recovered.isEmpty()) {
            return 0;
        }
        for (AsyncTaskRecord record : recovered) {
            if (StringUtils.isNotBlank(record.getDedupKey())) {
                releaseDedup(DEDUP_KEY_PREFIX + record.getDedupKey());
            }
            progressReporter.setStage(record.getId(), ProgressStage.FAILED);
        }
        log.info("启动恢复：source={}，{} 个中断的异步任务已标记失败", source, recovered.size());
        return recovered.size();
    }

    /**
     * 删除本人终态任务：清理未下载结果文件、进度 key，并逻辑删除任务。
     */
    public boolean deleteTask(String taskId, Long userId) {
        AsyncTaskRecord record = requireOwned(taskId, userId);
        AsyncTaskStatusEnum status = AsyncTaskStatusEnum.fromName(record.getStatus());
        if (status == null || !status.isTerminal()) {
            throw new ServiceException("任务进行中，暂不能删除");
        }
        destroyRecord(record);
        boolean deleted = store.logicalDelete(taskId, userId, new Date());
        if (!deleted) {
            throw new ServiceException("任务删除失败，请稍后重试");
        }
        return true;
    }

    /**
     * 查询本人任务记录。
     */
    public AsyncTaskRecord requireOwned(String taskId, Long userId) {
        if (StringUtils.isBlank(taskId)) {
            throw new ServiceException("任务ID不能为空");
        }
        AsyncTaskRecord record = store.findById(taskId);
        if (record == null || !userId.equals(record.getUserId())) {
            throw new ServiceException("任务不存在或无权访问");
        }
        return record;
    }

    /**
     * 查询任务记录（不校验归属，供服务内部使用）。
     */
    public AsyncTaskRecord findRecord(String taskId) {
        return StringUtils.isBlank(taskId) ? null : store.findById(taskId);
    }

    public ProgressReporter getProgressReporter() {
        return progressReporter;
    }

    public String getSource() {
        return source;
    }

    /**
     * 销毁结果文件：删除业务结果文件（幂等），条件更新任务 destroyed=1，清理进度。
     */
    private void destroyRecord(AsyncTaskRecord record) {
        List<String> fileIds = new ArrayList<>();
        if (StringUtils.isNotBlank(record.getResultFileId())) {
            fileIds.add(record.getResultFileId());
        }
        if (StringUtils.isNotBlank(record.getErrorFileId()) && !fileIds.contains(record.getErrorFileId())) {
            fileIds.add(record.getErrorFileId());
        }
        for (String fileId : fileIds) {
            try {
                resultFileStore.delete(fileId);
            } catch (Exception e) {
                log.warn("删除异步结果物理文件失败，继续进行状态销毁: taskId={}, fileId={}", record.getId(), fileId, e);
            }
        }
        Date now = new Date();
        store.markDestroyed(record.getId(), now);
        record.setDestroyed(1);
        record.setDownloadTime(now);
        record.setDestroyTime(now);
        progressReporter.clear(record.getId());
    }

    /**
     * 尝试用 Redis SETNX EX 抢占提交防重标记：抢到返回 true，同一任务已占位直接抛重复提交异常；
     * Redis 不可用时返回 false，由数据库唯一索引兜底。
     */
    private boolean tryAcquireDedup(String redisKey, String taskId, String bizType) {
        if (redisTemplate == null) {
            return false;
        }
        try {
            // 原子抢占防重 key，成功说明当前没有同任务正在提交
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(redisKey, taskId, dedupTtlSeconds, TimeUnit.SECONDS);
            if (Boolean.TRUE.equals(acquired)) {
                return true;
            }
            // 抢占失败说明 Redis 中已有同任务防重标记，直接拒绝重复提交
            log.info("异步任务重复提交被Redis拦截: bizType={}, redisKey={}", bizType, redisKey);
            throw new ServiceException(DUPLICATE_TASK_MESSAGE);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            // Redis 异常不能当作重复提交，降级由数据库查询与唯一索引兜底
            log.warn("Redis任务防重不可用，降级数据库唯一索引兜底: bizType={}, error={}", bizType, e.getMessage());
            return false;
        }
    }

    /**
     * 释放 Redis 防重标记：只做普通删除，数据库唯一索引仍负责最终兜底。
     */
    private void releaseDedup(String redisKey) {
        if (redisTemplate == null || StringUtils.isBlank(redisKey)) {
            return;
        }
        try {
            redisTemplate.delete(redisKey);
        } catch (Exception e) {
            log.debug("释放 Redis 任务防重键失败: key={}, error={}", redisKey, e.getMessage());
        }
    }

    /**
     * 计算去重键：sha256(userId:bizType:canonicalParamsJson)。
     */
    public String buildDedupKey(Long userId, String bizType, Map<String, Object> params) {
        String canonical = canonicalParamsJson(params);
        return sha256(userId + ":" + bizType + ":" + canonical);
    }

    /**
     * 参数规范化：去掉 pageNum/pageSize 与空值，Map 按 key 排序后序列化。
     */
    public String canonicalParamsJson(Map<String, Object> params) {
        Object normalized = normalizeValue(params == null ? Collections.emptyMap() : params);
        return JSON.toJSONString(normalized, JSONWriter.Feature.MapSortField);
    }

    @SuppressWarnings("unchecked")
    private Object normalizeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map) {
            Map<Object, Object> raw = (Map<Object, Object>) value;
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<Object, Object> entry : raw.entrySet()) {
                String key = entry.getKey() == null ? null : String.valueOf(entry.getKey());
                if (key == null || "pageNum".equals(key) || "pageSize".equals(key)) {
                    continue;
                }
                Object normalized = normalizeValue(entry.getValue());
                if (normalized == null) {
                    continue;
                }
                if (normalized instanceof String && ((String) normalized).trim().isEmpty()) {
                    continue;
                }
                sorted.put(key, normalized);
            }
            return sorted;
        }
        if (value instanceof Collection) {
            List<Object> list = new ArrayList<>();
            for (Object item : (Collection<Object>) value) {
                Object normalized = normalizeValue(item);
                if (normalized != null) {
                    list.add(normalized);
                }
            }
            return list;
        }
        if (value.getClass().isArray()) {
            List<Object> list = new ArrayList<>();
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                Object normalized = normalizeValue(java.lang.reflect.Array.get(value, i));
                if (normalized != null) {
                    list.add(normalized);
                }
            }
            return list;
        }
        return value;
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("计算任务去重键失败", e);
        }
    }

    private Date plusHours(Date base, int hours) {
        return Date.from(LocalDateTime.ofInstant(base.toInstant(), ZoneId.systemDefault())
                .plusHours(hours).atZone(ZoneId.systemDefault()).toInstant());
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > ERROR_MESSAGE_MAX_LENGTH
                ? message.substring(0, ERROR_MESSAGE_MAX_LENGTH) : message;
    }
}
