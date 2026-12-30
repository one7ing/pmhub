package com.laigeoffer.pmhub.api.workflow;

import com.laigeoffer.pmhub.api.workflow.config.WorkflowAsyncTaskFeignConfig;
import com.laigeoffer.pmhub.api.workflow.factory.AsyncTaskFeignFallbackFactory;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 任务中心聚合调用 workflow 服务的内部接口。
 *
 * @author pmhub
 */
@FeignClient(contextId = "workflowAsyncTaskFeignService", value = "pmhub-workflow",
        fallbackFactory = AsyncTaskFeignFallbackFactory.class,
        configuration = WorkflowAsyncTaskFeignConfig.class)
public interface AsyncTaskFeignService {

    @PostMapping("/workflow/async-task/inner/page")
    R<AsyncTaskInnerPage> innerPage(@RequestBody AsyncTaskInnerQuery query,
                                    @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    @GetMapping("/workflow/async-task/inner/summary")
    R<AsyncTaskSummary> innerSummary(@RequestParam("userId") Long userId,
                                     @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    @DeleteMapping("/workflow/async-task/inner/{taskId}")
    R<Void> innerDelete(@PathVariable("taskId") String taskId,
                        @RequestParam("userId") Long userId,
                        @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}