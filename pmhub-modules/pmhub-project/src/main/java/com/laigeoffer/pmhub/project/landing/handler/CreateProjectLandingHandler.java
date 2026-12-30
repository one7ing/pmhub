package com.laigeoffer.pmhub.project.landing.handler;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.dto.ApplyToProjectDTO;
import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;
import com.laigeoffer.pmhub.project.landing.exception.LandingTaskException;
import com.laigeoffer.pmhub.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 项目立项落地处理器。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CreateProjectLandingHandler implements ProjectLandingHandler {

    /** 立项动作编码 */
    public static final String POST_ACTION = "CREATE_PROJECT";

    private final ProjectService projectService;

    @Override
    public String postAction() {
        return POST_ACTION;
    }

    @Override
    public String execute(ProjectLandingTask task) {
        // 1. 解析审批通过时保存的业务快照
        ApplyToProjectDTO dto = buildDto(task);
        try {
            // 2. 调用项目服务内部立项逻辑，按 applyId 幂等
            return projectService.createFromApply(dto);
        } catch (LandingTaskException e) {
            throw e;
        } catch (Exception e) {
            // 3. 校验类错误不可重试，其余临时异常按可重试处理
            boolean retryable = !(e instanceof ServiceException) || isRetryableMessage(e.getMessage());
            log.warn("[落地任务] 立项执行失败，applyId={}，retryable={}，原因：{}",
                    task.getApplyId(), retryable, e.getMessage());
            throw new LandingTaskException(messageOf(e), retryable, e);
        }
    }

    /**
     * 从任务快照构造立项入参。
     *
     * @param task 落地任务
     * @return 立项入参
     */
    private ApplyToProjectDTO buildDto(ProjectLandingTask task) {
        JSONObject root = JSON.parseObject(task.getPayloadJson());
        JSONObject data = root == null ? null : root.getJSONObject("data");
        if (data == null) {
            throw new LandingTaskException("立项任务缺少业务数据快照", false);
        }
        ApplyToProjectDTO dto = new ApplyToProjectDTO();
        dto.setApplyId(task.getApplyId());
        dto.setApplyNo(task.getApplyNo());
        dto.setProjectName(data.getString("projectName"));
        dto.setDescription(data.getString("description"));
        dto.setLeaderId(data.getLong("leaderId"));
        dto.setLeaderName(data.getString("leaderName"));
        dto.setCollegeId(data.getLong("collegeId"));
        dto.setCollegeName(data.getString("collegeName"));
        dto.setBudget(data.getBigDecimal("budget"));
        dto.setBeginTime(parseDate(data.getString("beginTime")));
        dto.setEndTime(parseDate(data.getString("endTime")));
        if (StringUtils.isBlank(dto.getProjectName()) || dto.getLeaderId() == null) {
            throw new LandingTaskException("立项任务缺少项目名称或负责人", false);
        }
        return dto;
    }

    private Date parseDate(String text) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd").parse(text.trim());
        } catch (Exception e) {
            try {
                return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(text.trim());
            } catch (Exception ignored) {
                throw new LandingTaskException("立项任务日期格式不正确：" + text, false);
            }
        }
    }

    private boolean isRetryableMessage(String message) {
        if (message == null) {
            return false;
        }
        return message.contains("并发冲突") || message.contains("稍后重试") || message.contains("超时");
    }

    private String messageOf(Exception e) {
        return StringUtils.isBlank(e.getMessage()) ? e.getClass().getSimpleName() : e.getMessage();
    }
}