package com.laigeoffer.pmhub.api.workflow.factory;

import com.laigeoffer.pmhub.api.workflow.AsyncTaskFeignService;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerPage;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskInnerQuery;
import com.laigeoffer.pmhub.base.core.async.dto.AsyncTaskSummary;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * workflow 任务中心内部接口降级处理。
 *
 * @author pmhub
 */
@Component
public class AsyncTaskFeignFallbackFactory implements FallbackFactory<AsyncTaskFeignService> {

    private static final Logger log = LoggerFactory.getLogger(AsyncTaskFeignFallbackFactory.class);

    @Override
    public AsyncTaskFeignService create(Throwable throwable) {
        log.error("workflow 异步任务内部接口调用失败: {}", throwable.getMessage());
        return new AsyncTaskFeignService() {
            @Override
            public R<AsyncTaskInnerPage> innerPage(AsyncTaskInnerQuery query, String source) {
                return R.fail("workflow 服务暂不可用");
            }

            @Override
            public R<AsyncTaskSummary> innerSummary(Long userId, String source) {
                return R.fail("workflow 服务暂不可用");
            }

            @Override
            public R<Void> innerDelete(String taskId, Long userId, String source) {
                return R.fail("workflow 服务暂不可用");
            }
        };
    }
}