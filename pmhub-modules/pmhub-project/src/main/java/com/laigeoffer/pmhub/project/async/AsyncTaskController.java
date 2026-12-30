package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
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
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;

/**
 * 异步任务中心接口。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/async-task")
public class AsyncTaskController {

    private final AsyncTaskService asyncTaskService;
    private final AsyncTaskEngine projectAsyncTaskEngine;

    /**
     * 全部任务导出：任务数据范围由 Mapper 按当前用户计算。
     */
    @PostMapping("/task/export-all")
    public AjaxResult exportAllTasks() {
        return AjaxResult.success("导出任务已创建，可在任务中心下载", asyncTaskService.submitTaskExportAll());
    }

    /**
     * 选中任务导出。
     */
    @PostMapping("/task/export")
    public AjaxResult exportSelectedTasks(@RequestBody TaskExportAsyncRequest request) {
        if (request == null || request.getTaskIds() == null || request.getTaskIds().isEmpty()) {
            throw new ServiceException("请选择需要导出的任务");
        }
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                asyncTaskService.submitSelectedTaskExport(request.getTaskIds()));
    }

    /**
     * 创建异步导入任务。
     */
    @PostMapping("/task/import")
    public AjaxResult importTasks(@org.springframework.web.bind.annotation.RequestParam("file") MultipartFile file) {
        return AjaxResult.success("导入任务已创建，可在任务中心查看结果", asyncTaskService.submitTaskImport(file));
    }

    /**
     * 项目列表异步导出。筛选参数与“我的项目”列表一致，执行时沿用同一数据范围。
     */
    @PostMapping("/project/export")
    public AjaxResult exportProjects(@RequestBody(required = false) ProjectReqVO query) {
        return AjaxResult.success("项目导出任务已创建，可在任务中心下载",
                asyncTaskService.submitProjectExport(query));
    }

    /**
     * 台账异步导出。筛选参数与台账分页一致，执行时仍使用台账 Service 的数据权限。
     */
    @PostMapping("/ledger/export")
    public AjaxResult exportLedger(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) Integer runStage,
                                   @RequestParam(required = false) String leaderName,
                                   @RequestParam(required = false) Long collegeId) {
        return AjaxResult.success("台账导出任务已创建，可在任务中心下载",
                asyncTaskService.submitLedgerExport(keyword, runStage, leaderName, collegeId));
    }

    /**
     * 当前用户的异步任务分页。
     */
    @PostMapping("/page")
    public AjaxResult page(@RequestBody(required = false) AsyncTaskQuery query) {
        return AjaxResult.success(asyncTaskService.page(query == null ? new AsyncTaskQuery() : query));
    }

    /**
     * 任务详情。
     */
    @GetMapping("/{taskId}")
    public AjaxResult detail(@PathVariable String taskId) {
        return AjaxResult.success(asyncTaskService.getOwned(taskId));
    }

    /**
     * 下载异步结果。完整输出成功后立即销毁物理结果文件。
     */
    @GetMapping("/result/{taskId}")
    public void downloadResult(@PathVariable String taskId, HttpServletResponse response) {
        AsyncResultFileHandle result = asyncTaskService.openResult(taskId);
        boolean completed = false;
        try {
            Long size = result.getSizeBytes();
            // 统一下载响应头与流式写出
            DownloadWriter.writeAttachment(response, result.getInputStream(), result.getFileName(),
                    size != null && size > 0 ? size : null);
            completed = true;
        } catch (Exception e) {
            log.error("异步结果下载失败, taskId={}", taskId, e);
            throw new ServiceException("结果文件下载失败，请稍后重试");
        } finally {
            result.close();
            if (completed) {
                asyncTaskService.destroyAfterDownload(taskId);
            }
        }
    }

    /**
     * 内部接口：任务中心聚合分页。
     */
    @InnerAuth
    @PostMapping("/inner/page")
    public R<AsyncTaskInnerPage> innerPage(@RequestBody AsyncTaskInnerQuery query) {
        Long userId = query.getUserId();
        if (userId == null) {
            return R.fail("用户ID不能为空");
        }
        return R.ok(projectAsyncTaskEngine.innerPage(query));
    }

    /**
     * 内部接口：任务中心分类汇总。
     */
    @InnerAuth
    @GetMapping("/inner/summary")
    public R<AsyncTaskSummary> innerSummary(@RequestParam("userId") Long userId) {
        return R.ok(projectAsyncTaskEngine.summary(userId));
    }

    /**
     * 内部接口：删除任务中心任务（仅终态）。
     */
    @InnerAuth
    @DeleteMapping("/inner/{taskId}")
    public R<Void> innerDelete(@PathVariable("taskId") String taskId,
                               @RequestParam("userId") Long userId,
                               @RequestHeader(SecurityConstants.FROM_SOURCE) String source) {
        return projectAsyncTaskEngine.deleteTask(taskId, userId) ? R.ok() : R.fail("当前任务不可删除");
    }
}
