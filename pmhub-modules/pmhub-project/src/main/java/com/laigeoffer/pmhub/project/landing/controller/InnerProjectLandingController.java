package com.laigeoffer.pmhub.project.landing.controller;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.project.landing.domain.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.project.landing.service.ProjectLandingTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 项目服务内部落地任务接口，只给申报服务调用。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/inner/landing")
public class InnerProjectLandingController {

    private final ProjectLandingTaskService projectLandingTaskService;

    /**
     * 接收申报服务投递的落地任务。
     *
     * @param dto 投递入参
     * @return 接收结果
     */
    @InnerAuth
    @PostMapping("/submit")
    public R<LandingTaskAcceptVO> submit(@RequestBody LandingTaskSubmitDTO dto) {
        try {
            // 调用任务服务按 applyId 幂等接收
            return R.ok("操作成功", projectLandingTaskService.accept(dto));
        } catch (Exception e) {
            log.error("[落地任务] 接收失败，applyId={}", dto == null ? null : dto.getApplyId(), e);
            String msg = StringUtils.isBlank(e.getMessage()) ? e.getClass().getSimpleName() : e.getMessage();
            return R.fail(500, msg);
        }
    }
}