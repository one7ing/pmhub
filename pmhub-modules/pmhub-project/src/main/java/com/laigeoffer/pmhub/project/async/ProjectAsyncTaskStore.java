package com.laigeoffer.pmhub.project.async;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecordPage;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStore;
import com.laigeoffer.pmhub.project.mapper.AsyncTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * project 异步任务存储 SPI 实现（使用 pmhub-project 库 pmhub_async_task 表）。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class ProjectAsyncTaskStore implements AsyncTaskStore {

    private static final int DELETED_NO = 0;
    private static final int DELETED_YES = 1;
    private static final int NOT_DELETED = 0;

    private final AsyncTaskMapper asyncTaskMapper;

    @Override
    public void insert(AsyncTaskRecord record) {
        AsyncTask entity = toEntity(record);
        asyncTaskMapper.insert(entity);
    }

    @Override
    public AsyncTaskRecord findByDedupKey(String dedupKey) {
        if (dedupKey == null || dedupKey.trim().isEmpty()) {
            return null;
        }
        List<AsyncTask> list = asyncTaskMapper.selectList(new LambdaQueryWrapper<AsyncTask>()
                .eq(AsyncTask::getDedupKey, dedupKey)
                .eq(AsyncTask::getDeleted, NOT_DELETED)
                .last("limit 1"));
        return list.isEmpty() ? null : toRecord(list.get(0));
    }

    @Override
    public AsyncTaskRecord findById(String taskId) {
        if (taskId == null || taskId.trim().isEmpty()) {
            return null;
        }
        AsyncTask entity = asyncTaskMapper.selectById(taskId);
        if (entity == null || Integer.valueOf(DELETED_YES).equals(entity.getDeleted())) {
            return null;
        }
        return toRecord(entity);
    }

    @Override
    public boolean markRunning(String taskId, Date now) {
        return asyncTaskMapper.update(null, new LambdaUpdateWrapper<AsyncTask>()
                .eq(AsyncTask::getId, taskId)
                .eq(AsyncTask::getStatus, AsyncTaskStatusEnum.PENDING.name())
                .set(AsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(AsyncTask::getStartTime, now)
                .set(AsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean finish(String taskId, String status, int totalCount, int successCount, int failCount,
                          String resultFileId, String errorFileId, String errorMessage,
                          Date resultExpireTime, Date finishTime) {
        LambdaUpdateWrapper<AsyncTask> wrapper = new LambdaUpdateWrapper<AsyncTask>()
                .eq(AsyncTask::getId, taskId)
                .eq(AsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(AsyncTask::getStatus, status)
                .set(AsyncTask::getTotalCount, totalCount)
                .set(AsyncTask::getSuccessCount, successCount)
                .set(AsyncTask::getFailCount, failCount)
                .set(AsyncTask::getResultFileId, resultFileId)
                .set(AsyncTask::getErrorFileId, errorFileId)
                .set(AsyncTask::getErrorMessage, errorMessage)
                .set(AsyncTask::getDedupKey, null)
                .set(AsyncTask::getFinishTime, finishTime)
                .set(AsyncTask::getUpdateTime, finishTime);
        if (resultExpireTime != null) {
            wrapper.set(AsyncTask::getResultExpireTime, resultExpireTime);
        }
        return asyncTaskMapper.update(null, wrapper) > 0;
    }

    @Override
    public AsyncTaskRecordPage page(Long userId, int pageNum, int pageSize,
                                    String bizType, List<String> bizTypes, String status) {
        LambdaQueryWrapper<AsyncTask> wrapper = new LambdaQueryWrapper<AsyncTask>()
                .eq(AsyncTask::getUserId, userId)
                .eq(AsyncTask::getDeleted, NOT_DELETED)
                .eq(bizType != null && !bizType.isEmpty(), AsyncTask::getBizType, bizType)
                .in(bizTypes != null && !bizTypes.isEmpty(), AsyncTask::getBizType, bizTypes)
                .eq(status != null && !status.isEmpty(), AsyncTask::getStatus, status)
                .orderByDesc(AsyncTask::getCreateTime)
                .orderByDesc(AsyncTask::getId);
        Page<AsyncTask> page = asyncTaskMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<AsyncTaskRecord> records = page.getRecords().stream().map(this::toRecord).collect(Collectors.toList());
        return new AsyncTaskRecordPage(records, page.getTotal());
    }

    @Override
    public List<AsyncTaskRecord> listByUser(Long userId) {
        List<AsyncTask> list = asyncTaskMapper.selectList(new LambdaQueryWrapper<AsyncTask>()
                .eq(AsyncTask::getUserId, userId)
                .eq(AsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (AsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> listExpired(Date now) {
        List<AsyncTask> list = asyncTaskMapper.selectList(new LambdaQueryWrapper<AsyncTask>()
                .in(AsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .eq(AsyncTask::getDestroyed, 0)
                .isNotNull(AsyncTask::getResultExpireTime)
                .lt(AsyncTask::getResultExpireTime, now)
                .eq(AsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (AsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> recoverStuckRunning(Date now, String errorMessage) {
        List<AsyncTask> running = asyncTaskMapper.selectList(new LambdaQueryWrapper<AsyncTask>()
                .eq(AsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .eq(AsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> recovered = new ArrayList<>();
        for (AsyncTask task : running) {
            AsyncTaskRecord old = toRecord(task);
            int updated = asyncTaskMapper.update(null, new LambdaUpdateWrapper<AsyncTask>()
                    .eq(AsyncTask::getId, task.getId())
                    .eq(AsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                    .set(AsyncTask::getStatus, AsyncTaskStatusEnum.FAILED.name())
                    .set(AsyncTask::getErrorMessage, errorMessage)
                    .set(AsyncTask::getDedupKey, null)
                    .set(AsyncTask::getFinishTime, now)
                    .set(AsyncTask::getUpdateTime, now));
            if (updated > 0) {
                recovered.add(old);
            }
        }
        return recovered;
    }

    @Override
    public boolean markDestroyed(String taskId, Date now) {
        return asyncTaskMapper.update(null, new LambdaUpdateWrapper<AsyncTask>()
                .eq(AsyncTask::getId, taskId)
                .eq(AsyncTask::getDestroyed, 0)
                .set(AsyncTask::getDestroyed, 1)
                .set(AsyncTask::getDownloadTime, now)
                .set(AsyncTask::getDestroyTime, now)
                .set(AsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean logicalDelete(String taskId, Long userId, Date now) {
        return asyncTaskMapper.update(null, new LambdaUpdateWrapper<AsyncTask>()
                .eq(AsyncTask::getId, taskId)
                .eq(AsyncTask::getUserId, userId)
                .eq(AsyncTask::getDeleted, NOT_DELETED)
                .in(AsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .set(AsyncTask::getDeleted, DELETED_YES)
                .set(AsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean clearDedupKey(String taskId) {
        return asyncTaskMapper.update(null, new LambdaUpdateWrapper<AsyncTask>()
                .eq(AsyncTask::getId, taskId)
                .set(AsyncTask::getDedupKey, null)
                .set(AsyncTask::getUpdateTime, new Date())) > 0;
    }

    /**
     * 实体 -> 统一记录。
     */
    public AsyncTaskRecord toRecord(AsyncTask task) {
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId(task.getId());
        record.setUserId(task.getUserId());
        record.setProjectId(task.getProjectId());
        record.setBizType(task.getBizType());
        record.setTaskName(task.getTaskName());
        record.setStatus(task.getStatus());
        record.setTotalCount(task.getTotalCount());
        record.setSuccessCount(task.getSuccessCount());
        record.setFailCount(task.getFailCount());
        record.setQueryParams(task.getQueryParams());
        record.setDedupKey(task.getDedupKey());
        record.setResultFileId(task.getResultFileId());
        record.setErrorFileId(task.getErrorFileId());
        record.setErrorMessage(task.getErrorMessage());
        record.setResultExpireTime(task.getResultExpireTime());
        record.setDownloadTime(task.getDownloadTime());
        record.setDestroyTime(task.getDestroyTime());
        record.setDestroyed(task.getDestroyed());
        record.setStartTime(task.getStartTime());
        record.setFinishTime(task.getFinishTime());
        record.setDeleted(task.getDeleted());
        record.setCreateBy(task.getCreateBy());
        record.setCreateTime(task.getCreateTime());
        record.setUpdateBy(task.getUpdateBy());
        record.setUpdateTime(task.getUpdateTime());
        record.setReused(task.getReused());
        return record;
    }

    /**
     * 统一记录 -> 实体。
     */
    public AsyncTask toEntity(AsyncTaskRecord record) {
        AsyncTask task = new AsyncTask();
        task.setId(record.getId());
        task.setUserId(record.getUserId());
        task.setProjectId(record.getProjectId());
        task.setBizType(record.getBizType());
        task.setTaskName(record.getTaskName());
        task.setStatus(record.getStatus());
        task.setTotalCount(record.getTotalCount());
        task.setSuccessCount(record.getSuccessCount());
        task.setFailCount(record.getFailCount());
        task.setQueryParams(record.getQueryParams());
        task.setDedupKey(record.getDedupKey());
        task.setResultFileId(record.getResultFileId());
        task.setErrorFileId(record.getErrorFileId());
        task.setErrorMessage(record.getErrorMessage());
        task.setResultExpireTime(record.getResultExpireTime());
        task.setDownloadTime(record.getDownloadTime());
        task.setDestroyTime(record.getDestroyTime());
        task.setDestroyed(record.getDestroyed());
        task.setStartTime(record.getStartTime());
        task.setFinishTime(record.getFinishTime());
        task.setDeleted(record.getDeleted());
        task.setCreateBy(record.getCreateBy());
        task.setCreateTime(record.getCreateTime());
        task.setUpdateBy(record.getUpdateBy());
        task.setUpdateTime(record.getUpdateTime());
        task.setReused(record.getReused());
        return task;
    }
}