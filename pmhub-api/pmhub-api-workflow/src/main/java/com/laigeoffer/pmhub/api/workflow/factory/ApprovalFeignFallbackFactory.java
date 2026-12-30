package com.laigeoffer.pmhub.api.workflow.factory;

import com.laigeoffer.pmhub.api.workflow.ApprovalFeignService;
import com.laigeoffer.pmhub.api.workflow.domain.ApprovalTraceDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 审批轨迹查询的降级处理。
 * <p>
 * 返回空列表而不是 fail：结题报告的「审批记录」是补充章节，
 * workflow 服务抖一下不该让整份报告导不出来。调用方拿到空列表时会在
 * 报告里写「无可用的审批记录」，比直接报错有用。
 *
 * @author pmhub
 */
@Component
public class ApprovalFeignFallbackFactory implements FallbackFactory<ApprovalFeignService> {

    private static final Logger log = LoggerFactory.getLogger(ApprovalFeignFallbackFactory.class);

    @Override
    public ApprovalFeignService create(Throwable throwable) {
        log.error("审批轨迹查询失败:{}", throwable.getMessage());
        return new ApprovalFeignService() {
            @Override
            public R<List<ApprovalTraceDTO>> listNodes(String applyNo, String source) {
                return R.ok(Collections.<ApprovalTraceDTO>emptyList());
            }
        };
    }
}
