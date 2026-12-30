package com.laigeoffer.pmhub.workflow.async;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecordPage;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStore;
import com.laigeoffer.pmhub.workflow.mapper.WorkflowAsyncTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * workflow 异步任务存储 SPI 实现（pmhub-workflow 库 pmhub_workflow_async_task 表）。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class WorkflowAsyncTaskStore implements AsyncTaskStore {

    private static final int DELETED_NO = 0;
    private static final int DELETED_YES = 1;
    private static final int NOT_DELETED = 0;

    private final WorkflowAsyncTaskMapper taskMapper;

    @Override
    public void insert(AsyncTaskRecord record) {
        taskMapper.insert(toEntity(record));
    }

    @Override
    public AsyncTaskRecord findByDedupKey(String dedupKey) {
        if (dedupKey == null || dedupKey.trim().isEmpty()) {
            return null;
        }
        List<WorkflowAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getDedupKey, dedupKey)
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED)
                .last("limit 1"));
        return list.isEmpty() ? null : toRecord(list.get(0));
    }

    @Override
    public AsyncTaskRecord findById(String taskId) {
        if (taskId == null || taskId.trim().isEmpty()) {
            return null;
        }
        WorkflowAsyncTask task = taskMapper.selectById(taskId);
        if (task == null || Integer.valueOf(DELETED_YES).equals(task.getDeleted())) {
            return null;
        }
        return toRecord(task);
    }

    @Override
    public boolean markRunning(String taskId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getId, taskId)
                .eq(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.PENDING.name())
                .set(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(WorkflowAsyncTask::getStartTime, now)
                .set(WorkflowAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean finish(String taskId, String status, int totalCount, int successCount, int failCount,
                          String resultFileId, String errorFileId, String errorMessage,
                          Date resultExpireTime, Date finishTime) {
        LambdaUpdateWrapper<WorkflowAsyncTask> wrapper = new LambdaUpdateWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getId, taskId)
                .eq(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .set(WorkflowAsyncTask::getStatus, status)
                .set(WorkflowAsyncTask::getTotalCount, totalCount)
                .set(WorkflowAsyncTask::getSuccessCount, successCount)
                .set(WorkflowAsyncTask::getFailCount, failCount)
                .set(WorkflowAsyncTask::getResultFileId, resultFileId)
                .set(WorkflowAsyncTask::getErrorFileId, errorFileId)
                .set(WorkflowAsyncTask::getErrorMessage, errorMessage)
                .set(WorkflowAsyncTask::getDedupKey, null)
                .set(WorkflowAsyncTask::getFinishTime, finishTime)
                .set(WorkflowAsyncTask::getUpdateTime, finishTime);
        if (resultExpireTime != null) {
            wrapper.set(WorkflowAsyncTask::getResultExpireTime, resultExpireTime);
        }
        return taskMapper.update(null, wrapper) > 0;
    }

    @Override
    public AsyncTaskRecordPage page(Long userId, int pageNum, int pageSize,
                                    String bizType, List<String> bizTypes, String status) {
        LambdaQueryWrapper<WorkflowAsyncTask> wrapper = new LambdaQueryWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getUserId, userId)
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED)
                .eq(bizType != null && !bizType.isEmpty(), WorkflowAsyncTask::getBizType, bizType)
                .in(bizTypes != null && !bizTypes.isEmpty(), WorkflowAsyncTask::getBizType, bizTypes)
                .eq(status != null && !status.isEmpty(), WorkflowAsyncTask::getStatus, status)
                .orderByDesc(WorkflowAsyncTask::getCreateTime)
                .orderByDesc(WorkflowAsyncTask::getId);
        Page<WorkflowAsyncTask> page = taskMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<AsyncTaskRecord> records = page.getRecords().stream().map(this::toRecord).collect(Collectors.toList());
        return new AsyncTaskRecordPage(records, page.getTotal());
    }

    @Override
    public List<AsyncTaskRecord> listByUser(Long userId) {
        List<WorkflowAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getUserId, userId)
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (WorkflowAsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> listExpired(Date now) {
        List<WorkflowAsyncTask> list = taskMapper.selectList(new LambdaQueryWrapper<WorkflowAsyncTask>()
                .in(WorkflowAsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .eq(WorkflowAsyncTask::getDestroyed, 0)
                .isNotNull(WorkflowAsyncTask::getResultExpireTime)
                .lt(WorkflowAsyncTask::getResultExpireTime, now)
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> records = new ArrayList<>();
        for (WorkflowAsyncTask task : list) {
            records.add(toRecord(task));
        }
        return records;
    }

    @Override
    public List<AsyncTaskRecord> recoverStuckRunning(Date now, String errorMessage) {
        List<WorkflowAsyncTask> running = taskMapper.selectList(new LambdaQueryWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED));
        List<AsyncTaskRecord> recovered = new ArrayList<>();
        for (WorkflowAsyncTask task : running) {
            AsyncTaskRecord old = toRecord(task);
            int updated = taskMapper.update(null, new LambdaUpdateWrapper<WorkflowAsyncTask>()
                    .eq(WorkflowAsyncTask::getId, task.getId())
                    .eq(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.RUNNING.name())
                    .set(WorkflowAsyncTask::getStatus, AsyncTaskStatusEnum.FAILED.name())
                    .set(WorkflowAsyncTask::getErrorMessage, errorMessage)
                    .set(WorkflowAsyncTask::getDedupKey, null)
                    .set(WorkflowAsyncTask::getFinishTime, now)
                    .set(WorkflowAsyncTask::getUpdateTime, now));
            if (updated > 0) {
                recovered.add(old);
            }
        }
        return recovered;
    }

    @Override
    public boolean markDestroyed(String taskId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getId, taskId)
                .eq(WorkflowAsyncTask::getDestroyed, 0)
                .set(WorkflowAsyncTask::getDestroyed, 1)
                .set(WorkflowAsyncTask::getDownloadTime, now)
                .set(WorkflowAsyncTask::getDestroyTime, now)
                .set(WorkflowAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean logicalDelete(String taskId, Long userId, Date now) {
        return taskMapper.update(null, new LambdaUpdateWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getId, taskId)
                .eq(WorkflowAsyncTask::getUserId, userId)
                .eq(WorkflowAsyncTask::getDeleted, NOT_DELETED)
                .in(WorkflowAsyncTask::getStatus,
                        AsyncTaskStatusEnum.SUCCESS.name(),
                        AsyncTaskStatusEnum.PARTIAL.name(),
                        AsyncTaskStatusEnum.FAILED.name())
                .set(WorkflowAsyncTask::getDeleted, DELETED_YES)
                .set(WorkflowAsyncTask::getUpdateTime, now)) > 0;
    }

    @Override
    public boolean clearDedupKey(String taskId) {
        return taskMapper.update(null, new LambdaUpdateWrapper<WorkflowAsyncTask>()
                .eq(WorkflowAsyncTask::getId, taskId)
                .set(WorkflowAsyncTask::getDedupKey, null)
                .set(WorkflowAsyncTask::getUpdateTime, new Date())) > 0;
    }

    public AsyncTaskRecord toRecord(WorkflowAsyncTask task) {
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
        record.setCreateBy(task.getUserName());
        record.setCreateTime(task.getCreateTime());
        record.setUpdateBy(task.getUserName());
        record.setUpdateTime(task.getUpdateTime());
        record.setReused(task.getReused());
        return record;
    }

    public WorkflowAsyncTask toEntity(AsyncTaskRecord record) {
        WorkflowAsyncTask task = new WorkflowAsyncTask();
        task.setId(record.getId());
        task.setUserId(record.getUserId());
        task.setUserName(record.getCreateBy());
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