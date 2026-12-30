package com.laigeoffer.pmhub.workflow.async;

import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;

/**
 * workflow 异步任务接口：申报列表异步导出、结果下载与任务中心内部聚合接口。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/async-task")
public class WorkflowAsyncTaskController {

    private final WorkflowAsyncTaskService workflowAsyncTaskService;
    private final AsyncTaskEngine workflowAsyncTaskEngine;

    /**
     * 提交申报列表异步导出，筛选条件与申报列表一致，执行时复用同一数据范围。
     */
    @PostMapping("/apply/export")
    public AjaxResult exportApply(@RequestBody(required = false) ApplyQueryDTO query) {
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                workflowAsyncTaskService.submitApplyExport(query));
    }

    /**
     * 当前用户 workflow 异步任务分页。
     */
    @PostMapping("/page")
    public AjaxResult page(@RequestBody(required = false) WorkflowAsyncTaskQuery query) {
        return AjaxResult.success(workflowAsyncTaskService.page(query == null ? new WorkflowAsyncTaskQuery() : query));
    }

    /**
     * 下载结果，完整输出后立即销毁物理文件。
     */
    @GetMapping("/result/{taskId}")
    public void downloadResult(@PathVariable String taskId, HttpServletResponse response) {
        AsyncResultFileHandle result = workflowAsyncTaskService.openResult(taskId);
        boolean completed = false;
        try {
            // 统一下载响应头与流式写出
            DownloadWriter.writeAttachment(response, result.getInputStream(), result.getFileName(),
                    result.getSizeBytes() != null && result.getSizeBytes() > 0 ? result.getSizeBytes() : null);
            completed = true;
        } catch (Exception e) {
            log.error("workflow 异步结果下载失败, taskId={}", taskId, e);
            throw new ServiceException("结果文件下载失败，请稍后重试");
        } finally {
            result.close();
            if (completed) {
                workflowAsyncTaskService.destroyAfterDownload(taskId);
            }
        }
    }

    /**
     * 内部接口：任务中心聚合分页。
     */
    @InnerAuth
    @PostMapping("/inner/page")
    public R<AsyncTaskInnerPage> innerPage(@RequestBody AsyncTaskInnerQuery query) {
        if (query.getUserId() == null) {
            return R.fail("用户ID不能为空");
        }
        return R.ok(workflowAsyncTaskEngine.innerPage(query));
    }

    /**
     * 内部接口：任务中心分类汇总。
     */
    @InnerAuth
    @GetMapping("/inner/summary")
    public R<AsyncTaskSummary> innerSummary(@RequestParam("userId") Long userId) {
        return R.ok(workflowAsyncTaskEngine.summary(userId));
    }

    /**
     * 内部接口：删除任务中心任务（仅终态）。
     */
    @InnerAuth
    @DeleteMapping("/inner/{taskId}")
    public R<Void> innerDelete(@PathVariable("taskId") String taskId,
                               @RequestParam("userId") Long userId,
                               @RequestHeader(SecurityConstants.FROM_SOURCE) String source) {
        return workflowAsyncTaskEngine.deleteTask(taskId, userId) ? R.ok() : R.fail("当前任务不可删除");
    }
}