package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * project 异步任务业务服务：负责业务入参校验、源文件落盘与任务提交，执行/去重/销毁统一委托公共内核。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncTaskServiceImpl implements AsyncTaskService {

    private static final DateTimeFormatter FILE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final AsyncTaskEngine projectAsyncTaskEngine;
    private final ProjectAsyncTaskStore projectAsyncTaskStore;
    private final FileStorage fileStorage;
    private final ProjectFileAccessGuard accessGuard;

    @Override
    public AsyncTask submit(String bizType, String taskName, String projectId, Map<String, Object> params) {
        if (StringUtils.isBlank(bizType)) {
            throw new ServiceException("任务类型不能为空");
        }
        AsyncTaskSubmitRequest request = new AsyncTaskSubmitRequest();
        request.setUserId(SecurityUtils.getUserId());
        request.setUsername(SecurityUtils.getUsername());
        request.setProjectId(projectId);
        request.setBizType(bizType);
        request.setTaskName(taskName);
        request.setParams(params == null ? new HashMap<>() : params);
        AsyncTaskRecord record = projectAsyncTaskEngine.submit(request);
        AsyncTask task = projectAsyncTaskStore.toEntity(record);
        task.setReused(record.getReused());
        task.setProgress(projectAsyncTaskEngine.getProgressReporter().snapshot(record.getId()));
        return task;
    }

    @Override
    public AsyncTask submitTaskExportAll() {
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        return submit(BIZ_TASK_EXPORT_ALL, "全部任务导出_" + suffix, null, Map.of("scope", "all"));
    }

    @Override
    public AsyncTask submitSelectedTaskExport(List<String> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            throw new ServiceException("请选择需要导出的任务");
        }
        String projectId = null;
        for (String taskId : taskIds) {
            Project project = accessGuard.assertTaskMember(taskId);
            if (projectId == null) {
                projectId = project.getId();
            }
        }
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        return submit(BIZ_TASK_EXPORT_SELECTED, "选中任务导出_" + suffix, projectId,
                Map.of("taskIds", taskIds));
    }

    @Override
    public AsyncTask submitTaskImport(MultipartFile file) {
        StoredImportFile stored = storeImportSource(file, "async/import-source", "任务导入");
        Map<String, Object> params = new HashMap<>();
        params.put("storageKey", stored.storageKey());
        params.put("originalName", stored.originalName());
        params.put("sizeBytes", stored.sizeBytes());
        return submit(BIZ_TASK_IMPORT, "任务导入_" + stored.suffix(), null, params);
    }

    @Override
    public AsyncTask submitProjectExport(ProjectReqVO query) {
        ProjectReqVO source = query == null ? new ProjectReqVO() : query;
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Map<String, Object> params = new HashMap<>();
        // 项目列表固定按“我的项目”范围导出，与项目列表页的数据口径保持一致
        params.put("type", "my");
        putIfNotBlank(params, "keyword", source.getKeyword());
        putIfNotBlank(params, "leaderName", source.getLeaderName());
        putIfNotBlank(params, "deadlineStatus", source.getDeadlineStatus());
        putIfNotBlank(params, "sortField", source.getSortField());
        putIfNotBlank(params, "sortOrder", source.getSortOrder());
        putIfNotNull(params, "collegeId", source.getCollegeId());
        putIfNotNull(params, "runStage", source.getRunStage());
        return submit(BIZ_PROJECT_EXPORT, "项目列表导出_" + suffix, null, params);
    }

    @Override
    public AsyncTask submitLedgerExport(String keyword, Integer runStage, String leaderName, Long collegeId) {
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", keyword);
        params.put("runStage", runStage);
        params.put("leaderName", leaderName);
        params.put("collegeId", collegeId);
        return submit(BIZ_LEDGER_EXPORT, "项目台账导出_" + suffix, null, params);
    }

    @Override
    public AsyncTask submitTestCaseExport(String libraryId, List<String> ids, String moduleId, Boolean includeSub) {
        if (StringUtils.isBlank(libraryId)) {
            throw new ServiceException("用例库 ID 不能为空");
        }
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Map<String, Object> params = new HashMap<>();
        params.put("libraryId", libraryId);
        params.put("ids", ids == null ? new ArrayList<>() : ids);
        params.put("moduleId", moduleId);
        params.put("includeSub", Boolean.TRUE.equals(includeSub));
        return submit(BIZ_TEST_CASE_EXPORT, "用例导出_" + suffix, null, params);
    }

    @Override
    public AsyncTask submitTestCaseImport(MultipartFile file, String libraryId, String moduleId) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("导入文件不能为空");
        }
        if (StringUtils.isBlank(libraryId)) {
            throw new ServiceException("导入目标用例库不能为空");
        }
        StoredImportFile stored = storeImportSource(file, "async/test-case-import-source", "用例导入");
        Map<String, Object> params = new HashMap<>();
        params.put("storageKey", stored.storageKey());
        params.put("originalName", stored.originalName());
        params.put("sizeBytes", stored.sizeBytes());
        params.put("libraryId", libraryId);
        params.put("moduleId", moduleId);
        return submit(BIZ_TEST_CASE_IMPORT, "用例导入_" + stored.suffix(), null, params);
    }

    @Override
    public AsyncTask submitPlanCasesExport(String planId, List<String> planCaseIds) {
        if (StringUtils.isBlank(planId)) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Map<String, Object> params = new HashMap<>();
        params.put("planId", planId);
        params.put("planCaseIds", planCaseIds == null ? new ArrayList<>() : planCaseIds);
        return submit(BIZ_TEST_PLAN_CASE_EXPORT, "计划用例导出_" + suffix, null, params);
    }

    @Override
    public AsyncTask submitTestReportExport(String reportId) {
        if (StringUtils.isBlank(reportId)) {
            throw new ServiceException("测试报告 ID 不能为空");
        }
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        Map<String, Object> params = new HashMap<>();
        params.put("reportId", reportId);
        return submit(BIZ_TEST_REPORT_EXPORT, "测试报告导出_" + suffix, null, params);
    }

    @Override
    public com.github.pagehelper.PageInfo<AsyncTask> page(AsyncTaskQuery query) {
        AsyncTaskQuery safeQuery = query == null ? new AsyncTaskQuery() : query;
        Long userId = SecurityUtils.getUserId();
        int pageNum = safeQuery.getPageNum() == null || safeQuery.getPageNum() < 1 ? 1 : safeQuery.getPageNum();
        int pageSize = safeQuery.getPageSize() == null || safeQuery.getPageSize() < 1 ? 10 : safeQuery.getPageSize();
        com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery innerQuery = new com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery();
        innerQuery.setUserId(userId);
        innerQuery.setPageNum(pageNum);
        innerQuery.setPageSize(pageSize);
        innerQuery.setBizType(safeQuery.getBizType());
        innerQuery.setStatus(safeQuery.getStatus());
        var page = projectAsyncTaskEngine.innerPage(innerQuery);
        List<AsyncTask> list = new ArrayList<>();
        for (var item : page.getList()) {
            AsyncTask task = projectAsyncTaskStore.toEntity(toRecord(item));
            task.setProgress(projectAsyncTaskEngine.getProgressReporter().snapshot(task.getId()));
            list.add(task);
        }
        com.github.pagehelper.PageInfo<AsyncTask> pageInfo = new com.github.pagehelper.PageInfo<>(list);
        pageInfo.setTotal(page.getTotal());
        pageInfo.setPageNum(pageNum);
        pageInfo.setPageSize(pageSize);
        return pageInfo;
    }

    @Override
    public AsyncTask getOwned(String taskId) {
        AsyncTaskRecord record = projectAsyncTaskEngine.requireOwned(taskId, SecurityUtils.getUserId());
        AsyncTask task = projectAsyncTaskStore.toEntity(record);
        ProgressSnapshot snapshot = projectAsyncTaskEngine.getProgressReporter().snapshot(taskId);
        task.setProgress(snapshot);
        return task;
    }

    @Override
    public AsyncResultFileHandle openResult(String taskId) {
        return projectAsyncTaskEngine.openResult(taskId, SecurityUtils.getUserId());
    }

    @Override
    public void destroyAfterDownload(String taskId) {
        projectAsyncTaskEngine.destroyAfterDownload(taskId);
    }

    @Override
    @Scheduled(cron = "0 11 * * * ?")
    public int cleanExpiredResults() {
        return projectAsyncTaskEngine.cleanExpiredResults();
    }

    /**
     * 服务启动时恢复残留的 RUNNING 任务（进程崩溃/重启导致中断）。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        int recovered = projectAsyncTaskEngine.recoverOnStartup();
        if (recovered > 0) {
            log.warn("project 启动恢复残留异步任务 {} 个", recovered);
        }
    }

    /**
     * 校验并将导入源文件写入统一存储。
     */
    private StoredImportFile storeImportSource(MultipartFile file, String bizDir, String label) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("导入文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || !originalName.toLowerCase().matches(".*\\.(xlsx|xls)$")) {
            throw new ServiceException("仅支持 .xls、.xlsx 格式文件");
        }
        String suffix = LocalDateTime.now().format(FILE_TIME_FORMATTER);
        try (InputStream in = file.getInputStream()) {
            var stored = fileStorage.store(in, StoreFileRequest.builder()
                    .bizDir(bizDir)
                    .originalName(originalName)
                    .contentType(file.getContentType())
                    .build());
            return new StoredImportFile(stored.getStorageKey(), originalName, stored.getSizeBytes(), suffix);
        } catch (IOException e) {
            log.error("保存{}文件失败", label, e);
            throw new ServiceException("导入文件读取失败，请重新上传");
        }
    }

    /**
     * 将内核分页项还原为任务记录，仅取业务需要的字段。
     */
    private AsyncTaskRecord toRecord(com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem item) {
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId(item.getId());
        record.setUserId(SecurityUtils.getUserId());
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
        return record;
    }

    private void putIfNotBlank(Map<String, Object> params, String key, String value) {
        if (StringUtils.isNotBlank(value)) {
            params.put(key, value.trim());
        }
    }

    private void putIfNotNull(Map<String, Object> params, String key, Object value) {
        if (value != null) {
            params.put(key, value);
        }
    }

    private record StoredImportFile(String storageKey, String originalName, Long sizeBytes, String suffix) {
    }
}