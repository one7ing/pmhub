package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.enums.ProjectStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.utils.DateUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectMember;
import com.laigeoffer.pmhub.project.domain.ProjectStage;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskExcelVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskImportErrorVO;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectStageMapper;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 任务 Excel 异步导入执行器。
 * <p>
 * 逐行校验、分批落库；整批失败时降级逐行事务，失败行生成错误报告，不因为一行错误回滚全部数据。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskImportAsyncExecutor implements AsyncTaskHandler {

    private static final int IMPORT_BATCH_SIZE = 100;
    private static final List<String> EXPECTED_HEADERS = List.of(
            "项目编码(必填)", "任务名称(必填)", "优先级(必填)", "执行人(必填)",
            "开始时间", "结束时间", "截止时间");

    private final ProjectTaskService projectTaskService;
    private final ProjectFileAccessGuard accessGuard;
    private final UserFeignService userFeignService;
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final ProjectStageMapper projectStageMapper;
    private final FileStorage fileStorage;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TASK_IMPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        String storageKey = stringParam(params, "storageKey");
        String originalName = stringParam(params, "originalName");
        if (StringUtils.isBlank(storageKey)) {
            throw new ServiceException("导入文件不存在，请重新上传");
        }
        context.getProgressReporter().init(context.getTaskId(), 0);

        Map<String, LoginUser> userCache = new ConcurrentHashMap<>();
        Map<String, Project> projectCache = new ConcurrentHashMap<>();
        Map<String, Set<Long>> memberCache = new ConcurrentHashMap<>();
        Map<String, Boolean> stageCache = new ConcurrentHashMap<>();
        TaskImportRowListener rowListener = new TaskImportRowListener(
                userCache, projectCache, memberCache, stageCache);

        try (InputStream in = fileStorage.open(storageKey)) {
            EasyExcel.read(in, TaskExcelVO.class, rowListener).sheet().doRead();
            rowListener.flushPending();
        } catch (ServiceException e) {
            deleteQuietly(storageKey);
            throw e;
        } catch (Exception e) {
            deleteQuietly(storageKey);
            log.error("读取导入 Excel 失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("Excel 解析失败，请确认使用最新模板");
        }

        int total = rowListener.getTotal();
        if (total == 0) {
            deleteQuietly(storageKey);
            throw new ServiceException("Excel 中没有可导入的数据");
        }

        List<TaskImportErrorVO> errors = rowListener.getErrors();
        int success = rowListener.getSuccessCount();

        String errorFileId = null;
        if (!errors.isEmpty()) {
            errorFileId = writeErrorReport(context, originalName, errors);
        }
        int fail = errors.size();
        context.getProgressReporter().setTotal(context.getTaskId(), total);
        if (total > 0) {
            context.getProgressReporter().markRange(context.getTaskId(), 0, total);
        }
        deleteQuietly(storageKey);
        return new AsyncTaskExecutionResult(total, success, fail, null, errorFileId, null);
    }

    private void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            fileStorage.delete(storageKey);
        } catch (Exception ignored) {
            // 源文件清理失败不影响导入结果
        }
    }

    /**
     * EasyExcel 逐行读取监听器：读取一行、校验一行，有效行按批提交；批量失败后降级逐行提交。
     */
    private final class TaskImportRowListener extends AnalysisEventListener<TaskExcelVO> {

        private final Map<String, LoginUser> userCache;
        private final Map<String, Project> projectCache;
        private final Map<String, Set<Long>> memberCache;
        private final Map<String, Boolean> stageCache;
        private final List<TaskImportErrorVO> errors = new ArrayList<>();
        private final List<PendingImportRow> pendingRows = new ArrayList<>(IMPORT_BATCH_SIZE);
        private int total;
        private int successCount;

        private TaskImportRowListener(Map<String, LoginUser> userCache,
                                      Map<String, Project> projectCache,
                                      Map<String, Set<Long>> memberCache,
                                      Map<String, Boolean> stageCache) {
            this.userCache = userCache;
            this.projectCache = projectCache;
            this.memberCache = memberCache;
            this.stageCache = stageCache;
        }

        @Override
        public void invokeHeadMap(Map<Integer, String> headMap, AnalysisContext context) {
            for (int i = 0; i < EXPECTED_HEADERS.size(); i++) {
                if (!EXPECTED_HEADERS.get(i).equals(headMap == null ? null : headMap.get(i))) {
                    throw new ServiceException("导入模板表头不匹配，请下载最新模板后重新导入");
                }
            }
        }

        @Override
        public void invoke(TaskExcelVO row, AnalysisContext context) {
            total++;
            Integer rowIndex = context.readRowHolder() == null ? null : context.readRowHolder().getRowIndex();
            int rowNum = rowIndex == null ? total + 1 : rowIndex + 1;
            try {
                validateRow(row, userCache, projectCache, memberCache, stageCache);
                pendingRows.add(new PendingImportRow(rowNum, row));
                if (pendingRows.size() >= IMPORT_BATCH_SIZE) {
                    flushPending();
                }
            } catch (Exception e) {
                log.warn("任务导入第 {} 行校验失败: {}", rowNum, e.getMessage());
                errors.add(toErrorRow(rowNum, row, e.getMessage()));
            }
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // 剩余不足一批的数据由 execute 在读取完成后统一 flush。
        }

        private void flushPending() {
            if (pendingRows.isEmpty()) {
                return;
            }
            if (pendingRows.size() == 1) {
                importSingle(pendingRows.get(0));
                pendingRows.clear();
                return;
            }

            List<TaskExcelVO> batch = pendingRows.stream().map(PendingImportRow::data).collect(Collectors.toList());
            try {
                projectTaskService.importTask(batch);
                successCount += pendingRows.size();
                pendingRows.clear();
            } catch (Exception batchError) {
                log.warn("批量导入 {} 条任务失败，降级逐行导入: {}", batch.size(), batchError.getMessage());
                List<PendingImportRow> retryRows = new ArrayList<>(pendingRows);
                pendingRows.clear();
                retryRows.forEach(this::importSingle);
            }
        }

        private void importSingle(PendingImportRow pendingRow) {
            try {
                projectTaskService.importTask(List.of(pendingRow.data()));
                successCount++;
            } catch (Exception e) {
                log.warn("任务导入第 {} 行落库失败: {}", pendingRow.rowNum(), e.getMessage());
                errors.add(toErrorRow(pendingRow.rowNum(), pendingRow.data(), e.getMessage()));
            }
        }

        private int getTotal() {
            return total;
        }

        private int getSuccessCount() {
            return successCount;
        }

        private List<TaskImportErrorVO> getErrors() {
            return errors;
        }
    }

    private record PendingImportRow(int rowNum, TaskExcelVO data) {
    }

    private void validateRow(TaskExcelVO row,
                             Map<String, LoginUser> userCache,
                             Map<String, Project> projectCache,
                             Map<String, Set<Long>> memberCache,
                             Map<String, Boolean> stageCache) {
        if (row == null) {
            throw new ServiceException("空行");
        }
        if (StringUtils.isBlank(row.getProjectCode())) {
            throw new ServiceException("项目编码不能为空");
        }
        if (StringUtils.isBlank(row.getTaskName())) {
            throw new ServiceException("任务名称不能为空");
        }
        if (row.getTaskName().trim().length() > 100) {
            throw new ServiceException("任务名称不能超过 100 个字符");
        }
        if (StringUtils.isBlank(row.getUsername())) {
            throw new ServiceException("执行人账号不能为空");
        }
        validatePriority(row.getTaskPriority());
        validateDate("开始时间", row.getBeginTime());
        validateDate("结束时间", row.getEndTime());
        validateDate("截止时间", row.getCloseTime());

        Project project = projectCache.computeIfAbsent(row.getProjectCode().trim(), this::requireProject);
        accessGuard.assertProjectMember(project.getId());

        LoginUser loginUser = userCache.computeIfAbsent(row.getUsername().trim(), this::requireUser);
        Long userId = loginUser.getUserId();
        Set<Long> memberIds = memberCache.computeIfAbsent(project.getId(), this::loadMemberIds);
        if (!memberIds.contains(userId)) {
            throw new ServiceException("执行人不是该项目成员");
        }
        Boolean hasStage = stageCache.computeIfAbsent(project.getId(), this::hasStage);
        if (!hasStage) {
            throw new ServiceException("项目尚未配置阶段，无法导入任务");
        }
    }

    private void validatePriority(String raw) {
        if (StringUtils.isBlank(raw)) {
            throw new ServiceException("优先级不能为空");
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > 4) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            throw new ServiceException("优先级必须是 0-4 的数字");
        }
    }

    private void validateDate(String label, String value) {
        if (StringUtils.isNotBlank(value) && DateUtils.parseDate(value.trim()) == null) {
            throw new ServiceException(label + "日期格式不正确，应为 yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss");
        }
    }

    private Project requireProject(String code) {
        List<Project> projects = projectMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Project>()
                        .eq(Project::getProjectCode, code));
        List<Project> activeProjects = projects == null ? List.of() : projects.stream()
                .filter(project -> project.getDeleted() == null || project.getDeleted() == 0)
                .collect(Collectors.toList());
        if (activeProjects.isEmpty()) {
            throw new ServiceException("项目编码不存在或项目已删除");
        }
        if (activeProjects.size() > 1) {
            throw new ServiceException("项目编码对应多个有效项目，请先清理重复项目编码");
        }
        return activeProjects.get(0);
    }

    private LoginUser requireUser(String username) {
        R<LoginUser> result = userFeignService.info(username, SecurityConstants.INNER);
        LoginUser loginUser = result == null ? null : result.getData();
        if (loginUser == null || loginUser.getUser() == null) {
            throw new ServiceException("执行人账号不存在");
        }
        return loginUser;
    }

    private Set<Long> loadMemberIds(String projectId) {
        List<ProjectMember> members = projectMemberMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectMember>()
                        .eq(ProjectMember::getPtId, projectId)
                        .eq(ProjectMember::getType, ProjectStatusEnum.PROJECT.getStatusName()));
        if (members == null || members.isEmpty()) {
            return new HashSet<>();
        }
        return members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
    }

    private Boolean hasStage(String projectId) {
        Long count = projectStageMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectStage>()
                        .eq(ProjectStage::getProjectId, projectId));
        return count != null && count > 0;
    }

    private TaskImportErrorVO toErrorRow(int rowNum, TaskExcelVO row, String message) {
        TaskImportErrorVO error = new TaskImportErrorVO();
        error.setRowNum(rowNum);
        if (row != null) {
            error.setProjectCode(row.getProjectCode());
            error.setTaskName(row.getTaskName());
            error.setTaskPriority(row.getTaskPriority());
            error.setUsername(row.getUsername());
            error.setBeginTime(row.getBeginTime());
            error.setEndTime(row.getEndTime());
            error.setCloseTime(row.getCloseTime());
        }
        error.setErrorMessage(StringUtils.isBlank(message) ? "导入失败" : message);
        return error;
    }

    private String writeErrorReport(AsyncTaskContext context, String originalName, List<TaskImportErrorVO> errors) {
        String baseName = StringUtils.isBlank(originalName) ? "任务导入" : originalName.replaceAll("\\.[^.]+$", "");
        String fileName = baseName + "-错误报告.xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-task-import-error-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                EasyExcel.write(out, TaskImportErrorVO.class).sheet("失败明细").doWrite(errors);
            }
            try (InputStream in = Files.newInputStream(tempFile)) {
                return resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/import-error", in);
            }
        } catch (Exception e) {
            log.error("生成导入错误报告失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("部分数据导入失败，且错误报告生成失败");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响主流程
                }
            }
        }
    }

    private String stringParam(Map<String, Object> params, String key) {
        Object value = params.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
