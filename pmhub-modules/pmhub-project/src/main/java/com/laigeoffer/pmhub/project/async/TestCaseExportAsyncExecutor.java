package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseExportVO;
import com.laigeoffer.pmhub.project.service.ITestCaseService;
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
 * 用例 Excel 异步导出执行器（支持导出选中 / 全部 / 按模块筛选）。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TestCaseExportAsyncExecutor implements AsyncTaskHandler {

    private static final int PROGRESS_UNIT_ROWS = 500;

    private final ITestCaseService caseService;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TEST_CASE_EXPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        String libraryId = asString(params.get("libraryId"));
        String moduleId = asString(params.get("moduleId"));
        Boolean includeSub = Boolean.TRUE.equals(params.get("includeSub"))
                || "true".equals(String.valueOf(params.get("includeSub")));
        List<String> ids = new ArrayList<>();
        Object rawIds = params.get("ids");
        if (rawIds instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    ids.add(String.valueOf(item));
                }
            }
        }
        List<TestCaseExportVO> rows = caseService.exportRows(libraryId, ids, moduleId, includeSub);
        if (rows == null || rows.isEmpty()) {
            throw new ServiceException("当前筛选条件下没有可导出的用例");
        }
        int units = Math.max(1, (rows.size() + PROGRESS_UNIT_ROWS - 1) / PROGRESS_UNIT_ROWS);
        context.getProgressReporter().init(context.getTaskId(), units);
        String fileName = context.getTaskName() + ".xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-test-case-export-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                EasyExcel.write(out, TestCaseExportVO.class).sheet("测试用例").doWrite(rows);
            }
            context.getProgressReporter().markRange(context.getTaskId(), 0, units);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/test-case-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, rows.size());
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成用例导出文件失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成用例 Excel 文件失败，请稍后重试");
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (Exception e) {
            log.warn("删除用例导出临时文件失败, path={}", tempFile, e);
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