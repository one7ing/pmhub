package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseImportGroup;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseImportErrorVO;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseImportRow;
import com.laigeoffer.pmhub.project.mapper.ProjectFileMapper;
import com.laigeoffer.pmhub.project.service.ITestCaseService;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用例 Excel 异步导入执行器：连续相同「模块路径 + 用例名称」的行归并为一条用例的多步骤，
 * 模块路径不存在时自动创建，失败行写入错误报告。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TestCaseImportAsyncExecutor implements AsyncTaskHandler {

    private static final int MAX_IMPORT_ROWS = 2000;
    private static final int MAX_STEP_TEXT_LENGTH = 1000;
    private static final List<String> EXPECTED_HEADERS = List.of(
            "模块路径", "用例名称*", "优先级", "用例类型", "前置条件", "备注", "步骤序号", "步骤描述", "预期结果", "维护人");

    private final ITestCaseService caseService;
    private final FileStorage fileStorage;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TEST_CASE_IMPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        String storageKey = asString(params.get("storageKey"));
        String originalName = asString(params.get("originalName"));
        String libraryId = asString(params.get("libraryId"));
        String moduleId = asString(params.get("moduleId"));
        if (storageKey == null) {
            throw new ServiceException("导入文件不存在，请重新上传");
        }
        if (libraryId == null) {
            throw new ServiceException("导入目标用例库不能为空");
        }

        RowCollector collector = new RowCollector();
        try (InputStream in = fileStorage.open(storageKey)) {
            EasyExcel.read(in, TestCaseImportRow.class, collector).sheet().doRead();
        } catch (ServiceException e) {
            deleteQuietly(storageKey);
            throw e;
        } catch (Exception e) {
            deleteQuietly(storageKey);
            log.error("读取用例导入 Excel 失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("Excel 解析失败，请确认使用最新模板");
        }

        List<PendingRow> rows = collector.rows;
        if (rows.isEmpty()) {
            deleteQuietly(storageKey);
            throw new ServiceException("Excel 中没有可导入的数据");
        }
        if (rows.size() > MAX_IMPORT_ROWS) {
            deleteQuietly(storageKey);
            throw new ServiceException("单次导入不能超过 " + MAX_IMPORT_ROWS + " 行，请拆分后重新上传");
        }

        List<TestCaseImportErrorVO> errors = new ArrayList<>();
        Map<Integer, TestCaseImportRow> rowByNum = new HashMap<>();
        List<TestCaseImportGroup> groups = new ArrayList<>();
        String currentKey = null;
        int previousRowNum = -10;
        for (PendingRow pending : rows) {
            rowByNum.put(pending.rowNum, pending.row);
            String error = validateRow(pending.row);
            if (error != null) {
                errors.add(toErrorRow(pending.rowNum, pending.row, error));
                currentKey = null;
                continue;
            }
            String key = nullToEmpty(pending.row.getModulePath()).trim() + "|" + pending.row.getTitle().trim();
            boolean continues = currentKey != null && currentKey.equals(key) && pending.rowNum == previousRowNum + 1;
            if (!continues) {
                TestCaseImportGroup group = new TestCaseImportGroup();
                group.setModulePath(nullToEmpty(pending.row.getModulePath()).trim());
                group.setData(buildCaseData(pending.row));
                groups.add(group);
                currentKey = key;
            }
            TestCaseImportGroup group = groups.get(groups.size() - 1);
            group.getRowNums().add(pending.rowNum);
            TestStepDTO step = new TestStepDTO();
            step.setAction(trimToNull(pending.row.getAction()));
            step.setExpected(trimToNull(pending.row.getExpected()));
            if (step.getAction() != null || step.getExpected() != null) {
                group.getData().getSteps().add(step);
            }
            previousRowNum = pending.rowNum;
        }

        int total = rows.size();
        int success = 0;
        context.getProgressReporter().init(context.getTaskId(), Math.max(groups.size(), 1));
        int groupIndex = 0;
        for (TestCaseImportGroup group : groups) {
            groupIndex++;
            try {
                caseService.importCase(libraryId, moduleId, group);
                success += group.getRowNums().size();
            } catch (Exception e) {
                log.warn("用例导入落库失败: {}", e.getMessage());
                String message = e instanceof ServiceException && e.getMessage() != null ? e.getMessage() : "导入失败";
                for (Integer rowNum : group.getRowNums()) {
                    errors.add(toErrorRow(rowNum, rowByNum.get(rowNum), message));
                }
            }
            context.getProgressReporter().mark(context.getTaskId(), groupIndex);
        }

        String errorFileId = null;
        if (!errors.isEmpty()) {
            errorFileId = writeErrorReport(context, originalName, errors);
        }
        deleteQuietly(storageKey);
        return new AsyncTaskExecutionResult(total, success, errors.size(), null, errorFileId, null);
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

    private String validateRow(TestCaseImportRow row) {
        if (row == null) {
            return "空行";
        }
        String title = trimToNull(row.getTitle());
        if (title == null) {
            return "用例名称不能为空";
        }
        if (title.length() > 200) {
            return "用例名称不能超过 200 个字符";
        }
        String priority = row.getPriority() == null ? "" : row.getPriority().trim().toUpperCase();
        if (!priority.isEmpty() && !TestConstants.PRIORITY_CODES.contains(priority)) {
            return "优先级只能是 P0/P1/P2/P3";
        }
        String caseType = row.getCaseType() == null ? "" : row.getCaseType().trim().toUpperCase();
        if (!caseType.isEmpty() && !TestConstants.CASE_TYPES.contains(caseType)) {
            return "用例类型只能是 FUNC/API/PERF/COMPAT";
        }
        if (row.getPrecondition() != null && row.getPrecondition().length() > 1000) {
            return "前置条件不能超过 1000 个字符";
        }
        if (row.getAction() != null && row.getAction().length() > MAX_STEP_TEXT_LENGTH) {
            return "步骤描述不能超过 1000 个字符";
        }
        if (row.getExpected() != null && row.getExpected().length() > MAX_STEP_TEXT_LENGTH) {
            return "预期结果不能超过 1000 个字符";
        }
        if (row.getMaintainerName() != null && row.getMaintainerName().trim().length() > 64) {
            return "维护人不能超过 64 个字符";
        }
        return null;
    }

    private TestCaseSaveDTO buildCaseData(TestCaseImportRow row) {
        TestCaseSaveDTO data = new TestCaseSaveDTO();
        data.setTitle(row.getTitle().trim());
        String priority = row.getPriority() == null ? "" : row.getPriority().trim().toUpperCase();
        data.setPriority(priority.isEmpty() ? "P2" : priority);
        String caseType = row.getCaseType() == null ? "" : row.getCaseType().trim().toUpperCase();
        data.setCaseType(caseType.isEmpty() ? "FUNC" : caseType);
        data.setPrecondition(trimToNull(row.getPrecondition()));
        data.setRemark(trimToNull(row.getRemark()));
        data.setMaintainerName(trimToNull(row.getMaintainerName()));
        data.setSteps(new ArrayList<>());
        return data;
    }

    private TestCaseImportErrorVO toErrorRow(int rowNum, TestCaseImportRow row, String message) {
        TestCaseImportErrorVO vo = new TestCaseImportErrorVO();
        vo.setRowNum(rowNum);
        if (row != null) {
            vo.setModulePath(row.getModulePath());
            vo.setTitle(row.getTitle());
            vo.setPriority(row.getPriority());
            vo.setCaseType(row.getCaseType());
            vo.setPrecondition(row.getPrecondition());
            vo.setRemark(row.getRemark());
            vo.setStepNo(row.getStepNo());
            vo.setAction(row.getAction());
            vo.setExpected(row.getExpected());
            vo.setMaintainerName(row.getMaintainerName());
        }
        vo.setErrorMessage(message == null || message.isBlank() ? "导入失败" : message);
        return vo;
    }

    private String writeErrorReport(AsyncTaskContext context, String originalName, List<TestCaseImportErrorVO> errors) {
        String baseName = originalName == null ? "用例导入" : originalName.replaceAll("\\.[^.]+$", "");
        String fileName = baseName + "-错误报告.xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-test-case-import-error-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                EasyExcel.write(out, TestCaseImportErrorVO.class).sheet("失败明细").doWrite(errors);
            }
            try (InputStream in = Files.newInputStream(tempFile)) {
                return resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/test-case-import-error", in);
            }
        } catch (Exception e) {
            log.error("生成用例导入错误报告失败, taskId={}", context.getTaskId(), e);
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

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record PendingRow(int rowNum, TestCaseImportRow row) {
    }

    /**
     * EasyExcel 逐行收集监听器，校验表头并把行号一并记录。
     */
    private final class RowCollector extends AnalysisEventListener<TestCaseImportRow> {

        private final List<PendingRow> rows = new ArrayList<>();
        private boolean headerChecked;

        @Override
        public void invokeHeadMap(Map<Integer, String> headMap, AnalysisContext context) {
            if (headerChecked) {
                return;
            }
            headerChecked = true;
            for (int i = 0; i < EXPECTED_HEADERS.size(); i++) {
                String actual = headMap == null ? null : headMap.get(i);
                String expected = EXPECTED_HEADERS.get(i);
                boolean ok = expected.equals(actual) || (i == 1 && "用例名称".equals(actual));
                if (!ok) {
                    throw new ServiceException("导入模板表头不匹配，请下载最新模板后重新导入");
                }
            }
        }

        @Override
        public void invoke(TestCaseImportRow row, AnalysisContext context) {
            Integer rowIndex = context.readRowHolder() == null ? null : context.readRowHolder().getRowIndex();
            int rowNum = rowIndex == null ? rows.size() + 2 : rowIndex + 1;
            rows.add(new PendingRow(rowNum, row));
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // 行数据在读取完成后统一归并导入
        }
    }
}