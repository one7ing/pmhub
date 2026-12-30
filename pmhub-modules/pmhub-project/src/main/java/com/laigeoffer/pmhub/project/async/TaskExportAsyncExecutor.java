package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.alibaba.fastjson2.JSON;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskExportVO;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

/**
 * 任务 Excel 异步导出执行器（导出全部 / 选中任务）。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskExportAsyncExecutor implements AsyncTaskHandler {

    private static final int EXPORT_PAGE_SIZE = 500;

    private final ProjectTaskService projectTaskService;
    private final ProjectFileAccessGuard accessGuard;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TASK_EXPORT_ALL;
    }

    @Override
    public List<String> supportedBizTypes() {
        return Arrays.asList(AsyncTaskService.BIZ_TASK_EXPORT_ALL, AsyncTaskService.BIZ_TASK_EXPORT_SELECTED);
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        boolean selectedExport = AsyncTaskService.BIZ_TASK_EXPORT_SELECTED.equals(context.getBizType());
        String selectedTaskIds = null;
        if (selectedExport) {
            selectedTaskIds = requireTaskIds(params);
            // 异步执行时再次按项目成员关系鉴权，不能只信任创建任务时的前端参数
            for (String taskId : selectedTaskIds.split(",")) {
                if (taskId != null && !taskId.trim().isEmpty()) {
                    accessGuard.assertTaskMember(taskId.trim());
                }
            }
        }
        String fileName = context.getTaskName() + ".xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-task-export-", ".xlsx");
            int totalCount = writeExcel(context, tempFile, selectedExport, selectedTaskIds);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/task-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, totalCount);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成异步导出文件失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成 Excel 文件失败，请稍后重试");
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private int writeExcel(AsyncTaskContext context, Path tempFile, boolean selectedExport,
                           String selectedTaskIds) throws Exception {
        String sheetName = selectedExport ? "任务数据" : "全部任务数据";
        context.getProgressReporter().init(context.getTaskId(), 0);
        try (OutputStream out = Files.newOutputStream(tempFile);
             ExcelWriter writer = EasyExcel.write(out, TaskExportVO.class).build()) {
            WriteSheet sheet = EasyExcel.writerSheet(sheetName).build();
            if (selectedExport) {
                List<TaskExportVO> rows = projectTaskService.export(selectedTaskIds);
                writer.write(rows, sheet);
                int total = rows == null ? 0 : rows.size();
                context.getProgressReporter().setTotal(context.getTaskId(), Math.max(total, 1));
                if (total > 0) {
                    context.getProgressReporter().markRange(context.getTaskId(), 0, total);
                }
                return total;
            }
            int total = 0;
            int pageNum = 1;
            while (true) {
                List<TaskExportVO> rows = projectTaskService.exportAllPage(pageNum, EXPORT_PAGE_SIZE);
                if (rows == null || rows.isEmpty()) {
                    break;
                }
                writer.write(rows, sheet);
                total += rows.size();
                context.getProgressReporter().mark(context.getTaskId(), pageNum - 1L);
                if (rows.size() < EXPORT_PAGE_SIZE) {
                    break;
                }
                pageNum++;
            }
            // 无法提前预估总行数：用实际批次数补齐 total，终态由引擎置 100%
            context.getProgressReporter().setTotal(context.getTaskId(), Math.max(pageNum, 1));
            return total;
        }
    }

    private String requireTaskIds(Map<String, Object> params) {
        Object raw = params.get("taskIds");
        if (raw == null) {
            throw new ServiceException("导出任务ID不能为空");
        }
        String taskIds;
        if (raw instanceof Iterable<?> iterable) {
            taskIds = StreamSupport.stream(iterable.spliterator(), false)
                    .map(String::valueOf)
                    .reduce((a, b) -> a + "," + b)
                    .orElse("");
        } else if (raw.getClass().isArray()) {
            taskIds = String.join(",", JSON.parseArray(JSON.toJSONString(raw), String.class));
        } else {
            taskIds = String.valueOf(raw);
        }
        if (taskIds.trim().isEmpty()) {
            throw new ServiceException("导出任务ID不能为空");
        }
        return taskIds;
    }

    private void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (Exception e) {
            log.warn("删除导出临时文件失败, path={}", tempFile, e);
        }
    }
}