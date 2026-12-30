package com.laigeoffer.pmhub.system.async;

import com.laigeoffer.pmhub.api.project.ProjectAsyncTaskFeignService;
import com.laigeoffer.pmhub.api.workflow.AsyncTaskFeignService;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskCategoryStat;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerItem;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 任务中心聚合服务：并行聚合 system 本地任务与 project / workflow 内部接口。
 * <p>
 * 任一来源不可用时仅降级该来源（记录 degradedSources），不影响其余来源的展示。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class TaskCenterService {

    private static final int MAX_INNER_FETCH = 200;
    private static final long FEIGN_WAIT_SECONDS = 3L;

    private final AsyncTaskEngine systemAsyncTaskEngine;
    private final ProjectAsyncTaskFeignService projectAsyncTaskFeignService;
    private final AsyncTaskFeignService workflowAsyncTaskFeignService;
    private final Executor taskCenterExecutor;

    public TaskCenterService(AsyncTaskEngine systemAsyncTaskEngine,
                             ProjectAsyncTaskFeignService projectAsyncTaskFeignService,
                             AsyncTaskFeignService workflowAsyncTaskFeignService,
                             @Qualifier("taskCenterExecutor") Executor taskCenterExecutor) {
        this.systemAsyncTaskEngine = systemAsyncTaskEngine;
        this.projectAsyncTaskFeignService = projectAsyncTaskFeignService;
        this.workflowAsyncTaskFeignService = workflowAsyncTaskFeignService;
        this.taskCenterExecutor = taskCenterExecutor;
    }

    /**
     * 聚合分页：各来源取前 pageNum*pageSize 条，合并排序后切片。
     */
    public Map<String, Object> page(Long userId, Integer pageNumParam, Integer pageSizeParam,
                                    String category, String bizType, String status) {
        int pageNum = pageNumParam == null || pageNumParam < 1 ? 1 : pageNumParam;
        int pageSize = pageSizeParam == null || pageSizeParam < 1 ? 10 : Math.min(pageSizeParam, 100);
        int fetchSize = Math.min(pageNum * pageSize, MAX_INNER_FETCH);

        List<String> degraded = java.util.Collections.synchronizedList(new ArrayList<>());

        CompletableFuture<SourceResult> localFuture = CompletableFuture.supplyAsync(() -> {
            try {
                AsyncTaskInnerQuery q = buildQuery(userId, 1, fetchSize, category, bizType, status);
                AsyncTaskInnerPage page = systemAsyncTaskEngine.innerPage(q);
                return new SourceResult(page.getList(), page.getTotal(), false);
            } catch (Exception e) {
                log.error("任务中心聚合本地 system 任务失败", e);
                return new SourceResult(null, 0, true);
            }
        }, taskCenterExecutor);
        CompletableFuture<SourceResult> projectFuture = CompletableFuture.supplyAsync(() -> {
            try {
                R<AsyncTaskInnerPage> resp = projectAsyncTaskFeignService.innerPage(
                        buildQuery(userId, 1, fetchSize, category, bizType, status), SecurityConstants.INNER);
                return toSourceResult(resp);
            } catch (Exception e) {
                log.warn("任务中心聚合 project 任务失败: {}", e.getMessage());
                return new SourceResult(null, 0, true);
            }
        }, taskCenterExecutor);
        CompletableFuture<SourceResult> workflowFuture = CompletableFuture.supplyAsync(() -> {
            try {
                R<AsyncTaskInnerPage> resp = workflowAsyncTaskFeignService.innerPage(
                        buildQuery(userId, 1, fetchSize, category, bizType, status), SecurityConstants.INNER);
                return toSourceResult(resp);
            } catch (Exception e) {
                log.warn("任务中心聚合 workflow 任务失败: {}", e.getMessage());
                return new SourceResult(null, 0, true);
            }
        }, taskCenterExecutor);

        SourceResult local = await(localFuture, "system");
        SourceResult project = await(projectFuture, "project");
        SourceResult workflow = await(workflowFuture, "workflow");
        if (local.degraded) {
            degraded.add("system");
        }
        if (project.degraded) {
            degraded.add("project");
        }
        if (workflow.degraded) {
            degraded.add("workflow");
        }

        List<AsyncTaskInnerItem> merged = new ArrayList<>();
        merged.addAll(safeList(local.items));
        merged.addAll(safeList(project.items));
        merged.addAll(safeList(workflow.items));
        merged.sort(Comparator
                .comparing(AsyncTaskInnerItem::getCreateTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AsyncTaskInnerItem::getId, Comparator.nullsLast(Comparator.reverseOrder())));
        long total = local.total + project.total + workflow.total;
        int fromIndex = Math.min((pageNum - 1) * pageSize, merged.size());
        int toIndex = Math.min(fromIndex + pageSize, merged.size());
        List<AsyncTaskInnerItem> pageList = new ArrayList<>(merged.subList(fromIndex, toIndex));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("list", pageList);
        result.put("total", total);
        result.put("pageNum", pageNum);
        result.put("pageSize", pageSize);
        result.put("degradedSources", degraded);
        return result;
    }

    /**
     * 聚合分类汇总：合并三来源的总数、运行中、成功、失败及按业务分类统计。
     */
    public AsyncTaskSummary summary(Long userId) {
        List<String> degraded = java.util.Collections.synchronizedList(new ArrayList<>());
        CompletableFuture<AsyncTaskSummary> localFuture = CompletableFuture.supplyAsync(
                () -> systemAsyncTaskEngine.summary(userId), taskCenterExecutor);
        CompletableFuture<AsyncTaskSummary> projectFuture = CompletableFuture.supplyAsync(() -> {
            R<AsyncTaskSummary> resp = projectAsyncTaskFeignService.innerSummary(userId, SecurityConstants.INNER);
            return R.isSuccess(resp) && resp.getData() != null ? resp.getData() : null;
        }, taskCenterExecutor);
        CompletableFuture<AsyncTaskSummary> workflowFuture = CompletableFuture.supplyAsync(() -> {
            R<AsyncTaskSummary> resp = workflowAsyncTaskFeignService.innerSummary(userId, SecurityConstants.INNER);
            return R.isSuccess(resp) && resp.getData() != null ? resp.getData() : null;
        }, taskCenterExecutor);

        AsyncTaskSummary local = awaitSummary(localFuture, "system");
        AsyncTaskSummary project = awaitSummary(projectFuture, "project");
        AsyncTaskSummary workflow = awaitSummary(workflowFuture, "workflow");
        if (local == null) {
            local = new AsyncTaskSummary();
            degraded.add("system");
        }
        if (project == null) {
            degraded.add("project");
            project = new AsyncTaskSummary();
        }
        if (workflow == null) {
            degraded.add("workflow");
            workflow = new AsyncTaskSummary();
        }
        AsyncTaskSummary merged = new AsyncTaskSummary();
        merged.setTotal(local.getTotal() + project.getTotal() + workflow.getTotal());
        merged.setRunning(local.getRunning() + project.getRunning() + workflow.getRunning());
        merged.setSuccess(local.getSuccess() + project.getSuccess() + workflow.getSuccess());
        merged.setFailed(local.getFailed() + project.getFailed() + workflow.getFailed());
        Map<String, AsyncTaskCategoryStat> statMap = new LinkedHashMap<>();
        for (AsyncTaskSummary source : List.of(local, project, workflow)) {
            for (AsyncTaskCategoryStat stat : source.getByCategory()) {
                AsyncTaskCategoryStat target = statMap.computeIfAbsent(stat.getCategory(), key -> {
                    AsyncTaskCategoryStat created = new AsyncTaskCategoryStat();
                    created.setCategory(stat.getCategory());
                    created.setCategoryName(stat.getCategoryName());
                    return created;
                });
                if (target.getCategoryName() == null) {
                    target.setCategoryName(stat.getCategoryName());
                }
                target.setTotal(target.getTotal() + stat.getTotal());
                target.setRunning(target.getRunning() + stat.getRunning());
                target.setSuccess(target.getSuccess() + stat.getSuccess());
                target.setFailed(target.getFailed() + stat.getFailed());
            }
        }
        merged.setByCategory(new ArrayList<>(statMap.values()));
        merged.setDegradedSources(degraded);
        return merged;
    }

    /**
     * 删除终态任务：按来源分发，远程失败时抛出明确提示。
     */
    public void delete(String source, String taskId, Long userId) {
        if (source == null || taskId == null || taskId.isBlank()) {
            throw new ServiceException("任务来源和任务ID不能为空");
        }
        switch (source.toLowerCase()) {
            case "system":
                if (!systemAsyncTaskEngine.deleteTask(taskId, userId)) {
                    throw new ServiceException("任务不存在、无权删除或尚未结束");
                }
                break;
            case "project":
                R<Void> projectResp = projectAsyncTaskFeignService.innerDelete(taskId, userId, SecurityConstants.INNER);
                if (!R.isSuccess(projectResp)) {
                    throw new ServiceException(projectResp == null ? "project 服务暂不可用" : projectResp.getMsg());
                }
                break;
            case "workflow":
                R<Void> workflowResp = workflowAsyncTaskFeignService.innerDelete(taskId, userId, SecurityConstants.INNER);
                if (!R.isSuccess(workflowResp)) {
                    throw new ServiceException(workflowResp == null ? "workflow 服务暂不可用" : workflowResp.getMsg());
                }
                break;
            default:
                throw new ServiceException("不支持的任务来源");
        }
    }

    private AsyncTaskInnerQuery buildQuery(Long userId, int pageNum, int pageSize,
                                           String category, String bizType, String status) {
        AsyncTaskInnerQuery query = new AsyncTaskInnerQuery();
        query.setUserId(userId);
        query.setPageNum(pageNum);
        query.setPageSize(pageSize);
        query.setCategory(category);
        query.setBizType(bizType);
        query.setStatus(status);
        return query;
    }

    private SourceResult toSourceResult(R<AsyncTaskInnerPage> resp) {
        if (resp == null || !R.isSuccess(resp) || resp.getData() == null) {
            return new SourceResult(null, 0, true);
        }
        return new SourceResult(resp.getData().getList(), resp.getData().getTotal(), false);
    }

    private SourceResult await(CompletableFuture<SourceResult> future, String source) {
        try {
            return future.get(FEIGN_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("任务中心聚合等待 {} 超时或失败: {}", source, e.getMessage());
            return new SourceResult(null, 0, true);
        }
    }

    private AsyncTaskSummary awaitSummary(CompletableFuture<AsyncTaskSummary> future, String source) {
        try {
            return future.get(FEIGN_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("任务中心汇总等待 {} 超时或失败: {}", source, e.getMessage());
            return null;
        }
    }

    private List<AsyncTaskInnerItem> safeList(List<AsyncTaskInnerItem> list) {
        return list == null ? new ArrayList<>() : list;
    }

    private static final class SourceResult {
        private final List<AsyncTaskInnerItem> items;
        private final long total;
        private final boolean degraded;

        private SourceResult(List<AsyncTaskInnerItem> items, long total, boolean degraded) {
            this.items = items;
            this.total = total;
            this.degraded = degraded;
        }
    }
}