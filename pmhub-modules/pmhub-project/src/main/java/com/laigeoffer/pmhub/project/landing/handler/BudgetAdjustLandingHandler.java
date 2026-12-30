package com.laigeoffer.pmhub.project.landing.handler;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.dto.ProjectBudgetAdjustDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBudgetAdjustVO;
import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;
import com.laigeoffer.pmhub.project.landing.exception.LandingTaskException;
import com.laigeoffer.pmhub.project.service.ProjectBudgetAdjustService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 预算累加落地处理器。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BudgetAdjustLandingHandler implements ProjectLandingHandler {

    /** 预算累加动作编码 */
    public static final String POST_ACTION = "UPDATE_PROJECT_BUDGET";

    private final ProjectBudgetAdjustService projectBudgetAdjustService;

    @Override
    public String postAction() {
        return POST_ACTION;
    }

    @Override
    public String execute(ProjectLandingTask task) {
        // 1. 从快照构造预算调整入参
        ProjectBudgetAdjustDTO dto = buildDto(task);
        try {
            // 2. 调用预算调整服务，按 applyId 幂等
            ProjectBudgetAdjustVO vo = projectBudgetAdjustService.adjust(dto);
            return vo != null && StringUtils.isNotBlank(vo.getProjectId()) ? vo.getProjectId() : dto.getProjectId();
        } catch (LandingTaskException e) {
            throw e;
        } catch (Exception e) {
            // 3. 业务校验错误不可重试，其余按可重试处理
            boolean retryable = !(e instanceof ServiceException) || isRetryableMessage(e.getMessage());
            log.warn("[落地任务] 预算累加执行失败，applyId={}，retryable={}，原因：{}",
                    task.getApplyId(), retryable, e.getMessage());
            throw new LandingTaskException(messageOf(e), retryable, e);
        }
    }

    private ProjectBudgetAdjustDTO buildDto(ProjectLandingTask task) {
        JSONObject root = JSON.parseObject(task.getPayloadJson());
        JSONObject data = root == null ? null : root.getJSONObject("data");
        if (data == null) {
            throw new LandingTaskException("预算任务缺少业务数据快照", false);
        }
        ProjectBudgetAdjustDTO dto = new ProjectBudgetAdjustDTO();
        dto.setApplyId(task.getApplyId());
        dto.setApplyNo(task.getApplyNo());
        dto.setProjectId(data.getString("projectId"));
        dto.setAmount(data.getBigDecimal("amount"));
        dto.setAdjustMode(StringUtils.isBlank(data.getString("adjustMode")) ? "ADD" : data.getString("adjustMode"));
        dto.setCreatedBy(StringUtils.isBlank(data.getString("createdBy")) ? "workflow" : data.getString("createdBy"));
        if (StringUtils.isBlank(dto.getProjectId()) || dto.getAmount() == null
                || dto.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new LandingTaskException("预算任务缺少关联项目或金额非法", false);
        }
        return dto;
    }

    private boolean isRetryableMessage(String message) {
        if (message == null) {
            return false;
        }
        return message.contains("并发") || message.contains("稍后重试") || message.contains("超时");
    }

    private String messageOf(Exception e) {
        return StringUtils.isBlank(e.getMessage()) ? e.getClass().getSimpleName() : e.getMessage();
    }
}