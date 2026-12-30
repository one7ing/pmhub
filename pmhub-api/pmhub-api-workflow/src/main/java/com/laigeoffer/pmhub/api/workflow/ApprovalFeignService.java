package com.laigeoffer.pmhub.api.workflow;

import com.laigeoffer.pmhub.api.workflow.domain.ApprovalTraceDTO;
import com.laigeoffer.pmhub.api.workflow.factory.ApprovalFeignFallbackFactory;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.ServiceNameConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 审批轨迹查询。给项目侧生成结题报告用。
 * <p>
 * 审批节点表在 pmhub-workflow 库，项目服务读不到，只能走这一次跨服务调用。
 * 拿不到时降级返回空列表——报告缺一章「审批记录」可以接受，
 * 整份报告导不出来不行（BR-06-3 的口径）。
 *
 * @author pmhub
 */
@FeignClient(contextId = "approvalFeignService", value = ServiceNameConstants.WORKFLOW_SERVICE,
        fallbackFactory = ApprovalFeignFallbackFactory.class)
public interface ApprovalFeignService {

    /**
     * 按申报编号查全部审批节点，按轮次、级别升序。
     *
     * @param applyNo 申报编号，项目表上的 apply_no
     * @param source  内部调用标记
     */
    @GetMapping("/workflow/apply/inner/nodes")
    R<List<ApprovalTraceDTO>> listNodes(@RequestParam("applyNo") String applyNo,
                                        @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}
