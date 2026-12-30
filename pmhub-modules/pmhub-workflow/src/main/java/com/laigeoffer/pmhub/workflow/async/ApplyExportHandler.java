package com.laigeoffer.pmhub.workflow.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyExportVO;
import com.laigeoffer.pmhub.workflow.apply.service.IApplyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

/**
 * 申报列表导出 Handler：参数为申报列表筛选条件，导出结果写入 workflow 结果文件表。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplyExportHandler implements AsyncTaskHandler {

    /** 导出业务类型，任务中心按此归类为“申报审批”。 */
    public static final String BIZ_APPLY_EXPORT = "APPLY_EXPORT";

    private final IApplyService applyService;
    private final ObjectMapper objectMapper;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return BIZ_APPLY_EXPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        ApplyQueryDTO query;
        try {
            query = params == null || params.isEmpty()
                    ? new ApplyQueryDTO() : objectMapper.convertValue(params, ApplyQueryDTO.class);
        } catch (Exception e) {
            log.error("申报导出参数解析失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("导出条件解析失败，请重新发起导出");
        }
        query.setPageNum(null);
        query.setPageSize(null);
        context.getProgressReporter().init(context.getTaskId(), 1);
        try {
            List<ApplyExportVO> rows = applyService.export(query);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            new ExcelUtil<>(ApplyExportVO.class).exportExcel(out, rows, "申报列表");
            context.getProgressReporter().mark(context.getTaskId(), 0);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileName = context.getTaskName() + "_" + context.getTaskId().substring(0, Math.min(8, context.getTaskId().length())) + ".xlsx";
            String fileId;
            try (InputStream input = new ByteArrayInputStream(out.toByteArray())) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "workflow/async-result", input);
            }
            int total = rows == null ? 0 : rows.size();
            return AsyncTaskExecutionResult.exportSuccess(fileId, total);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("workflow 申报列表导出执行失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("导出申报列表失败，请稍后重试");
        }
    }
}