package com.laigeoffer.pmhub.api.workflow.factory;

import com.laigeoffer.pmhub.api.workflow.ApplyLandingFeignService;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 申报单展示关联回填降级：失败只返回错误，不影响项目任务成功状态。
 *
 * @author pmhub
 */
@Component
public class ApplyLandingFeignFallbackFactory implements FallbackFactory<ApplyLandingFeignService> {

    @Override
    public ApplyLandingFeignService create(Throwable throwable) {
        return new ApplyLandingFeignService() {
            @Override
            public R<Void> bindProject(String applyId, String projectId, String source) {
                // 展示字段回填失败时只返回失败原因，不抛异常
                return R.fail(500, "回填申报单项目关联失败：" + throwable.getMessage());
            }
        };
    }
}