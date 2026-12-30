package com.laigeoffer.pmhub.system.async;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecordPage;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStore;
import com.laigeoffer.pmhub.system.mapper.SysAsyncTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * system 异步任务存储 SPI 实现（pmhub-system 库 sys_async_task 表）。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class SysAsyncTaskStore implements AsyncTaskStore {

    private static final int DELETED_NO = 0;
    private static final int DELETED_YES = 1;
    private static final int NOT_DELETED = 0;

    private final SysAsyncTaskMapper taskMapper;

    @Override
    public void insert(AsyncTaskRecord record) {
        taskMapper.insert(toEntity(record));
    }

    @Override
    public AsyncTaskRecord findByDedupKey(String dedupKey) {
        if (dedupKey == null || dedupKey.trim().isEmpty()) {
            return null;
        }
        List<SysAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getDedupKey, dedupKey)
                .eq(SysAsyncTask::getDeleted, NOT_DELETED)
                .last("limit 1"));
        return list.isEmpty() ? null : toRecord(list.get(0));
    }

    @Override
    public AsyncTaskRecord findById(String taskId) {
        if (taskId == null || taskId.trim().isEmpty()) {
            return null;
        }
        SysAsyncTask task = taskMapper.selectById(taskId);
        if (task == null || Integer.valueOf(DELETED_YES).equals(task.getDeleted())) {
            return null;
        }
        return toRecord(task);
    }

    @Override
    public boolean markRunning(String taskId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getId, taskId)
                .eq(SysAsyncTask::getStatus, AsyncTaskStatusEnum.PENDING.name())
                .set(SysAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(SysAsyncTask::getStartTime, now)
                .set(SysAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean finish(String taskId, String status, int totalCount, int successCount, int failCount,
                          String resultFileId, String errorFileId, String errorMessage,
                          Date resultExpireTime, Date finishTime) {
        LambdaUpdateWrapper<SysAsyncTask> wrapper = new LambdaUpdateWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getId, taskId)
                .eq(SysAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(SysAsyncTask::getStatus, status)
                .set(SysAsyncTask::getTotalCount, totalCount)
                .set(SysAsyncTask::getSuccessCount, successCount)
                .set(SysAsyncTask::getFailCount, failCount)
                .set(SysAsyncTask::getResultFileId, resultFileId)
                .set(SysAsyncTask::getErrorFileId, errorFileId)
                .set(SysAsyncTask::getErrorMessage, errorMessage)
                .set(SysAsyncTask::getDedupKey, null)
                .set(SysAsyncTask::getFinishTime, finishTime)
                .set(SysAsyncTask::getUpdateTime, finishTime);
        if (resultExpireTime != null) {
            wrapper.set(SysAsyncTask::getResultExpireTime, resultExpireTime);
        }
        return taskMapper.update(null, wrapper) > 0;
    }

    @Override
    public AsyncTaskRecordPage page(Long userId, int pageNum, int pageSize,
                                    String bizType, List<String> bizTypes, String status) {
        LambdaQueryWrapper<SysAsyncTask> wrapper = new LambdaQueryWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getUserId, userId)
                .eq(SysAsyncTask::getDeleted, NOT_DELETED)
                .eq(bizType != null && !bizType.isEmpty(), SysAsyncTask::getBizType, bizType)
                .in(bizTypes != null && !bizTypes.isEmpty(), SysAsyncTask::getBizType, bizTypes)
                .eq(status != null && !status.isEmpty(), SysAsyncTask::getStatus, status)
                .orderByDesc(SysAsyncTask::getCreateTime)
                .orderByDesc(SysAsyncTask::getId);
        Page<SysAsyncTask> page = taskMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<AsyncTaskRecord> records = page.getRecords().stream().map(this::toRecord).collect(Collectors.toList());
        return new AsyncTaskRecordPage(records, page.getTotal());
    }

    @Override
    public List<AsyncTaskRecord> listByUser(Long userId) {
        List<SysAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getUserId, userId)
                .eq(SysAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (SysAsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> listExpired(Date now) {
        List<SysAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<SysAsyncTask>()
                .in(SysAsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .eq(SysAsyncTask::getDestroyed, 0)
                .isNotNull(SysAsyncTask::getResultExpireTime)
                .lt(SysAsyncTask::getResultExpireTime, now)
                .eq(SysAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (SysAsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> recoverStuckRunning(Date now, String errorMessage) {
        List<SysAsyncTask> running = taskMapper.selectList(new LambdaQueryWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .eq(SysAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> recovered = new ArrayList<>();
        for (SysAsyncTask task : running) {
            AsyncTaskRecord old = toRecord(task);
            int updated = taskMapper.update(null, new LambdaUpdateWrapper<SysAsyncTask>()
                    .eq(SysAsyncTask::getId, task.getId())
                    .eq(SysAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                    .set(SysAsyncTask::getStatus, AsyncTaskStatusEnum.FAILED.name())
                    .set(SysAsyncTask::getErrorMessage, errorMessage)
                    .set(SysAsyncTask::getDedupKey, null)
                    .set(SysAsyncTask::getFinishTime, now)
                    .set(SysAsyncTask::getUpdateTime, now));
            if (updated > 0) {
                recovered.add(old);
            }
        }
        return recovered;
    }

    @Override
    public boolean markDestroyed(String taskId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getId, taskId)
                .eq(SysAsyncTask::getDestroyed, 0)
                .set(SysAsyncTask::getDestroyed, 1)
                .set(SysAsyncTask::getDownloadTime, now)
                .set(SysAsyncTask::getDestroyTime, now)
                .set(SysAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean logicalDelete(String taskId, Long userId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getId, taskId)
                .eq(SysAsyncTask::getUserId, userId)
                .eq(SysAsyncTask::getDeleted, NOT_DELETED)
                .in(SysAsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .set(SysAsyncTask::getDeleted, DELETED_YES)
                .set(SysAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean clearDedupKey(String taskId) {
        return taskMapper.update(null, new LambdaUpdateWrapper<SysAsyncTask>()
                .eq(SysAsyncTask::getId, taskId)
                .set(SysAsyncTask::getDedupKey, null)
                .set(SysAsyncTask::getUpdateTime, new Date())) > 0;
    }

    public AsyncTaskRecord toRecord(SysAsyncTask task) {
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

    public SysAsyncTask toEntity(AsyncTaskRecord record) {
        SysAsyncTask task = new SysAsyncTask();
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