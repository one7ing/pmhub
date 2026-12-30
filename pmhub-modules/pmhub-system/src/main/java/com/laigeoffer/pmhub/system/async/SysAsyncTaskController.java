package com.laigeoffer.pmhub.system.async;

import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.util.Map;

/**
 * 任务中心统一接口（系统管理）：分类分页、汇总、删除与 system 来源结果下载。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequestMapping("/system/async-task")
@RequiredArgsConstructor
public class SysAsyncTaskController {

    private final TaskCenterService taskCenterService;
    private final AsyncTaskEngine systemAsyncTaskEngine;

    /**
     * 任务中心分页：按业务分类、类型、状态筛选并聚合三服务任务。
     */
    @PostMapping("/page")
    public R<Map<String, Object>> page(@RequestBody(required = false) TaskCenterQuery query) {
        TaskCenterQuery safeQuery = query == null ? new TaskCenterQuery() : query;
        return R.ok(taskCenterService.page(SecurityUtils.getUserId(), safeQuery.getPageNum(),
                safeQuery.getPageSize(), safeQuery.getCategory(), safeQuery.getBizType(), safeQuery.getStatus()));
    }

    /**
     * 任务中心汇总：总数、运行中、成功、失败及各业务分类统计。
     */
    @GetMapping("/summary")
    public R<com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary> summary() {
        return R.ok(taskCenterService.summary(SecurityUtils.getUserId()));
    }

    /**
     * 删除任务（仅终态可删）；source 取 system / project / workflow。
     */
    @DeleteMapping("/{source}/{taskId}")
    public R<Void> delete(@PathVariable("source") String source, @PathVariable("taskId") String taskId) {
        taskCenterService.delete(source, taskId, SecurityUtils.getUserId());
        return R.ok();
    }

    /**
     * 下载 system 来源异步结果，完整输出后立即销毁物理文件。
     */
    @GetMapping("/result/{taskId}")
    public void downloadResult(@PathVariable("taskId") String taskId, HttpServletResponse response) {
        AsyncResultFileHandle result = systemAsyncTaskEngine.openResult(taskId, SecurityUtils.getUserId());
        boolean completed = false;
        try {
            DownloadWriter.writeAttachment(response, result.getInputStream(), result.getFileName(),
                    result.getSizeBytes() != null && result.getSizeBytes() > 0 ? result.getSizeBytes() : null);
            completed = true;
        } catch (Exception e) {
            log.error("system 异步结果下载失败, taskId={}", taskId, e);
            throw new ServiceException("结果文件下载失败，请稍后重试");
        } finally {
            result.close();
            if (completed) {
                systemAsyncTaskEngine.destroyAfterDownload(taskId);
            }
        }
    }

    /**
     * 清理 system 过期结果文件。
     */
    @Scheduled(cron = "0 37 * * * ?")
    public void cleanExpiredResults() {
        try {
            int count = systemAsyncTaskEngine.cleanExpiredResults();
            if (count > 0) {
                log.info("清理 system 过期异步结果文件 {} 个", count);
            }
        } catch (Exception e) {
            log.warn("清理 system 过期异步结果失败", e);
        }
    }

    /**
     * 启动恢复中断的 RUNNING 任务。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        try {
            int recovered = systemAsyncTaskEngine.recoverOnStartup();
            if (recovered > 0) {
                log.warn("system 启动恢复残留异步任务 {} 个", recovered);
            }
        } catch (Exception e) {
            log.warn("system 启动恢复异步任务失败", e);
        }
    }
}