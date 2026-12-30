package com.laigeoffer.pmhub.workflow.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * workflow 异步任务业务服务：申报列表导出提交、分页、下载与清理，执行统一委托公共内核。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowAsyncTaskService {

    public static final String BIZ_APPLY_EXPORT = ApplyExportHandler.BIZ_APPLY_EXPORT;

    private final AsyncTaskEngine workflowAsyncTaskEngine;
    private final WorkflowAsyncTaskStore workflowAsyncTaskStore;
    private final ObjectMapper objectMapper;

    /**
     * 提交申报列表异步导出任务。
     */
    public WorkflowAsyncTask submitApplyExport(ApplyQueryDTO query) {
        ApplyQueryDTO safeQuery = query == null ? new ApplyQueryDTO() : query;
        safeQuery.setPageNum(null);
        safeQuery.setPageSize(null);
        Map<String, Object> params;
        try {
            params = objectMapper.convertValue(safeQuery, Map.class);
        } catch (Exception e) {
            throw new ServiceException("导出条件序列化失败，请稍后重试");
        }
        AsyncTaskSubmitRequest request = new AsyncTaskSubmitRequest();
        request.setUserId(SecurityUtils.getUserId());
        request.setUsername(SecurityUtils.getUsername());
        request.setBizType(BIZ_APPLY_EXPORT);
        request.setTaskName("申报列表导出");
        request.setParams(params == null ? new HashMap<>() : params);
        AsyncTaskRecord record = workflowAsyncTaskEngine.submit(request);
        WorkflowAsyncTask task = workflowAsyncTaskStore.toEntity(record);
        task.setReused(record.getReused());
        task.setProgress(workflowAsyncTaskEngine.getProgressReporter().snapshot(record.getId()));
        return task;
    }

    /**
     * 当前用户异步任务分页（按创建时间倒序）。
     */
    public Map<String, Object> page(WorkflowAsyncTaskQuery query) {
        int pageNum = query == null || query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query == null || query.getPageSize() == null ? 10 : Math.min(Math.max(query.getPageSize(), 1), 200);
        Long userId = SecurityUtils.getUserId();
        AsyncTaskInnerQuery innerQuery = new AsyncTaskInnerQuery();
        innerQuery.setUserId(userId);
        innerQuery.setPageNum(pageNum);
        innerQuery.setPageSize(pageSize);
        var page = workflowAsyncTaskEngine.innerPage(innerQuery);
        List<WorkflowAsyncTask> list = new ArrayList<>();
        for (var item : page.getList()) {
            AsyncTaskRecord record = new AsyncTaskRecord();
            record.setId(item.getId());
            record.setUserId(userId);
            record.setBizType(item.getBizType());
            record.setTaskName(item.getTaskName());
            record.setStatus(item.getStatus());
            record.setTotalCount(item.getTotalCount());
            record.setSuccessCount(item.getSuccessCount());
            record.setFailCount(item.getFailCount());
            record.setErrorMessage(item.getErrorMessage());
            record.setDestroyed(item.getDestroyed());
            record.setResultExpireTime(item.getResultExpireTime());
            record.setFinishTime(item.getFinishTime());
            record.setCreateTime(item.getCreateTime());
            WorkflowAsyncTask task = workflowAsyncTaskStore.toEntity(record);
            ProgressSnapshot snapshot = workflowAsyncTaskEngine.getProgressReporter().snapshot(task.getId());
            task.setProgress(snapshot);
            list.add(task);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("list", list);
        result.put("total", page.getTotal());
        return result;
    }

    /**
     * 打开异步结果文件，调用方负责关闭流；下载完成后调用 {@link #destroyAfterDownload(String)}。
     */
    public AsyncResultFileHandle openResult(String taskId) {
        return workflowAsyncTaskEngine.openResult(taskId, SecurityUtils.getUserId());
    }

    /**
     * 下载成功后立即销毁结果文件。
     */
    public void destroyAfterDownload(String taskId) {
        workflowAsyncTaskEngine.destroyAfterDownload(taskId);
    }

    /**
     * 清理超过保留期的结果文件。
     */
    @Scheduled(cron = "0 23 * * * ?")
    public int cleanExpiredResults() {
        int count = workflowAsyncTaskEngine.cleanExpiredResults();
        if (count > 0) {
            log.info("清理 workflow 过期异步结果文件 {} 个", count);
        }
        return count;
    }

    /**
     * 服务重启后，把中断在 RUNNING 的任务标记失败。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedTasks() {
        int recovered = workflowAsyncTaskEngine.recoverOnStartup();
        if (recovered > 0) {
            log.warn("启动恢复：{} 个中断的 workflow 异步任务已标记失败", recovered);
        }
    }
}