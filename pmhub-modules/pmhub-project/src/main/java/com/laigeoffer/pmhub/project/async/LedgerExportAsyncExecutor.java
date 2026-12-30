package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerExportVO;
import com.laigeoffer.pmhub.project.service.IProjectLedgerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 项目台账异步导出执行器。
 * <p>
 * 台账 Service 内部按当前登录人计算数据范围；异步线程由任务框架恢复登录上下文，
 * 因此不能因为是后台任务就绕过“能看多少才能导多少”。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LedgerExportAsyncExecutor implements AsyncTaskHandler {

    private static final int PROGRESS_UNIT_ROWS = 500;

    private final IProjectLedgerService ledgerService;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_LEDGER_EXPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        String keyword = asString(params.get("keyword"));
        Integer runStage = asInteger(params.get("runStage"));
        String leaderName = asString(params.get("leaderName"));
        Long collegeId = asLong(params.get("collegeId"));

        List<LedgerExportVO> rows = ledgerService.exportLedger(keyword, runStage, leaderName, collegeId);
        int total = rows == null ? 0 : rows.size();
        if (total == 0) {
            throw new ServiceException("当前筛选条件下没有可导出的台账数据");
        }
        int units = Math.max(1, (total + PROGRESS_UNIT_ROWS - 1) / PROGRESS_UNIT_ROWS);
        context.getProgressReporter().init(context.getTaskId(), units);
        String fileName = context.getTaskName() + ".xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-ledger-export-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile);
                 ExcelWriter writer = EasyExcel.write(out, LedgerExportVO.class).build()) {
                WriteSheet sheet = EasyExcel.writerSheet("项目台账").build();
                writer.write(rows, sheet);
            }
            context.getProgressReporter().markRange(context.getTaskId(), 0, units);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/ledger-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, total);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成台账异步导出文件失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成台账 Excel 文件失败，请稍后重试");
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Integer asInteger(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(String.valueOf(value).trim());
    }

    private Long asLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (Exception e) {
            log.warn("删除台账导出临时文件失败, path={}", tempFile, e);
        }
    }
}