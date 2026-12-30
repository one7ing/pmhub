package com.laigeoffer.pmhub.workflow.apply.remote.factory;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ApplyToProjectDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustResultVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ProjectBriefVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * project 服务调用失败时的降级。
 * <p>
 * 这里只返回失败，不抛异常——调用方拿到失败结果后决定怎么办。
 * 审批通过这一刻不应该因为 project 建项目失败而回滚：
 * 老师已经审完了，审批结果必须落库，项目可以补建。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class ProjectFeignFallbackFactory implements FallbackFactory<ProjectFeignService> {

    @Override
    public ProjectFeignService create(Throwable throwable) {
        log.error("调用 project 服务失败：{}", throwable.getMessage());
        return new ProjectFeignService() {
            @Override
            public R<String> createFromApply(ApplyToProjectDTO dto, String source) {
                // 用 fail(code, msg) 而不是 fail(msg)：R 里 fail(String msg) 和 fail(T data)
                // 两个重载都返回 R<String>，一旦解析走偏，这句错误消息会落到 data 上，
                // 调用方拿 isNotBlank(data) 判断成功，就会把这句话当成项目 id 回填
                return R.fail(500, "立项失败：" + throwable.getMessage());
            }

            @Override
            public R<ProjectBriefVO> getProjectBrief(String projectId, String source) {
                // 查询项目信息失败时明确返回失败，避免把不存在的项目当成校验通过
                return R.fail(500, "查询项目失败：" + throwable.getMessage());
            }

            @Override
            public R<BudgetAdjustResultVO> adjustBudget(BudgetAdjustDTO dto, String source) {
                // 预算累加失败保留原因，详情页容错按未落地展示
                return R.fail(500, "预算调整失败：" + throwable.getMessage());
            }

            @Override
            public R<BudgetAdjustResultVO> getBudgetAdjust(String applyId, String source) {
                // 查询落地记录失败同样返回失败，详情页容错按未落地展示
                return R.fail(500, "查询预算落地记录失败：" + throwable.getMessage());
            }

            @Override
            public R<LandingTaskAcceptVO> submitLandingTask(LandingTaskSubmitDTO dto, String source) {
                // 投递失败返回统一失败结果，由申报服务投递表按退避重试
                return R.fail(500, "投递落地任务失败：" + throwable.getMessage());
            }
        };
    }
}
