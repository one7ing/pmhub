package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.domain.vo.test.PlanCaseExportVO;
import com.laigeoffer.pmhub.project.service.ITestPlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 测试计划用例异步导出执行器。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanCaseExportAsyncExecutor implements AsyncTaskHandler {

    private static final int PROGRESS_UNIT_ROWS = 500;

    private final ITestPlanService planService;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TEST_PLAN_CASE_EXPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        String planId = asString(params.get("planId"));
        List<String> planCaseIds = new ArrayList<>();
        Object rawIds = params.get("planCaseIds");
        if (rawIds instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    planCaseIds.add(String.valueOf(item));
                }
            }
        }
        List<PlanCaseExportVO> rows = planService.exportRows(planId, planCaseIds);
        if (rows == null || rows.isEmpty()) {
            throw new ServiceException("计划内没有可导出的用例");
        }
        int units = Math.max(1, (rows.size() + PROGRESS_UNIT_ROWS - 1) / PROGRESS_UNIT_ROWS);
        context.getProgressReporter().init(context.getTaskId(), units);
        String fileName = context.getTaskName() + ".xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-plan-case-export-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                EasyExcel.write(out, PlanCaseExportVO.class).sheet("计划用例").doWrite(rows);
            }
            context.getProgressReporter().markRange(context.getTaskId(), 0, units);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/plan-case-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, rows.size());
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成计划用例导出文件失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成计划用例 Excel 文件失败，请稍后重试");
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

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}