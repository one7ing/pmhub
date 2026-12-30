package com.laigeoffer.pmhub.api.project.factory;

import com.laigeoffer.pmhub.api.project.ProjectAsyncTaskFeignService;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * project 任务中心内部接口降级处理：调用失败返回 fail，由 system 标记 degradedSources。
 *
 * @author pmhub
 */
@Component
public class ProjectAsyncTaskFeignFallbackFactory implements FallbackFactory<ProjectAsyncTaskFeignService> {

    private static final Logger log = LoggerFactory.getLogger(ProjectAsyncTaskFeignFallbackFactory.class);

    @Override
    public ProjectAsyncTaskFeignService create(Throwable throwable) {
        log.error("project 异步任务内部接口调用失败: {}", throwable.getMessage());
        return new ProjectAsyncTaskFeignService() {
            @Override
            public R<AsyncTaskInnerPage> innerPage(AsyncTaskInnerQuery query, String source) {
                return R.fail("project 服务暂不可用");
            }

            @Override
            public R<AsyncTaskSummary> innerSummary(Long userId, String source) {
                return R.fail("project 服务暂不可用");
            }

            @Override
            public R<Void> innerDelete(String taskId, Long userId, String source) {
                return R.fail("project 服务暂不可用");
            }
        };
    }
}