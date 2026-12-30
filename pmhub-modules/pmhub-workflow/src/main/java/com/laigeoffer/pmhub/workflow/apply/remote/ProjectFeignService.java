package com.laigeoffer.pmhub.workflow.apply.remote;

import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ApplyToProjectDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustResultVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ProjectBriefVO;
import com.laigeoffer.pmhub.workflow.apply.remote.factory.ProjectFeignFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 调 project 服务建正式项目。
 * <p>
 * 审批通过后，申报单要变成一条正式项目记录，这一步必须跨服务。
 * 没有用 Seata：这个场景是"最终一致"——审批先过、项目晚几秒建出来，业务上完全能接受；
 * 用分布式事务反而把两个服务绑死，project 抖一下审批就卡住。
 * <p>
 * 防重复的做法在 project 侧：pmhub_project 上加 apply_no 唯一索引，
 * 重复调用时按 apply_no 查到已有记录就直接返回，所以超时重试是安全的。
 * <p>
 * project 侧已经实现了 {@code POST /project/inner/createFromApply}（带 @InnerAuth），
 * 幂等两道闸：先按 apply_no 查，查不到才建；并发时靠唯一索引 uk_apply_no 兜底。
 *
 * @author pmhub
 */
@FeignClient(contextId = "projectFeignService", value = "pmhub-project",
        fallbackFactory = ProjectFeignFallbackFactory.class)
public interface ProjectFeignService {

    /**
     * 审批通过后，用申报单建正式项目。
     *
     * @return 建出来的项目 id
     */
    @PostMapping("/project/inner/createFromApply")
    R<String> createFromApply(@RequestBody ApplyToProjectDTO dto,
                              @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    /**
     * 查询项目简要信息，用于预算申报校验关联项目并带出项目名与当前预算。
     *
     * @param projectId 项目 id
     * @return 项目简要信息
     */
    @GetMapping("/project/inner/projectBrief")
    R<ProjectBriefVO> getProjectBrief(@RequestParam("projectId") String projectId,
                                      @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    /**
     * 审批通过后按预算申报单追加项目预算，project 侧按 applyId 幂等。
     *
     * @param dto    调整入参
     * @param source 内部调用标识
     * @return 调整结果
     */
    @PostMapping("/project/inner/adjustBudget")
    R<BudgetAdjustResultVO> adjustBudget(@RequestBody BudgetAdjustDTO dto,
                                         @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    /**
     * 查询预算申报的落地记录，供申报详情展示。
     *
     * @param applyId 预算申报单 id
     * @param source  内部调用标识
     * @return 落地记录，未落地时 data 为空
     */
    @GetMapping("/project/inner/budget-adjust")
    R<BudgetAdjustResultVO> getBudgetAdjust(@RequestParam("applyId") String applyId,
                                            @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    /**
     * 投递落地任务到项目服务，项目侧按 applyId 幂等接收。
     *
     * @param dto    落地任务投递入参
     * @param source 内部调用标识
     * @return 接收结果
     */
    @PostMapping("/project/inner/landing/submit")
    R<LandingTaskAcceptVO> submitLandingTask(@RequestBody LandingTaskSubmitDTO dto,
                                             @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}
