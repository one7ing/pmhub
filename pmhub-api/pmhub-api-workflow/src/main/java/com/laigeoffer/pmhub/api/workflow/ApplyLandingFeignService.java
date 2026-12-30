package com.laigeoffer.pmhub.api.workflow;

import com.laigeoffer.pmhub.api.workflow.factory.ApplyLandingFeignFallbackFactory;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.ServiceNameConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 项目服务回填申报单展示关联的内部接口。
 *
 * @author pmhub
 */
@FeignClient(contextId = "applyLandingFeignService", value = ServiceNameConstants.WORKFLOW_SERVICE,
        fallbackFactory = ApplyLandingFeignFallbackFactory.class)
public interface ApplyLandingFeignService {

    /**
     * 立项成功后回填申报单展示用 project_id。
     *
     * @param applyId   申报单 id
     * @param projectId 项目 id
     * @param source    内部调用标识
     * @return 操作结果
     */
    @PostMapping("/workflow/apply/inner/{id}/bind-project")
    R<Void> bindProject(@PathVariable("id") String applyId,
                        @RequestParam("projectId") String projectId,
                        @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}