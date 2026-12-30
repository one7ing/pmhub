package com.laigeoffer.pmhub.workflow.apply.landing.service;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审批通过时组装落地业务数据快照。
 * <p>
 * 快照只在审批通过这一刻生成一次，后续项目服务执行时不再读取审批流程配置。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class ApplyLandingPayloadBuilder {

    /** 预算申报默认关联项目字段名 */
    private static final String DEFAULT_PROJECT_FIELD = "projectId";

    /** 预算申报默认金额字段名 */
    private static final String DEFAULT_AMOUNT_FIELD = "amount";

    /** 默认预算调整方式 */
    private static final String DEFAULT_BUDGET_MODE = "ADD";

    private final FormSchemaCodec formSchemaCodec;

    /**
     * 根据审批类型终审动作组装 payload。
     *
     * @param apply 申报单
     * @param type  审批类型
     * @return 终审动作为 NONE 时返回 null，否则返回快照
     */
    public Map<String, Object> build(ProjectApply apply, ApprovalTypeVO type) {
        // 1. 解析终审动作，NONE 或未配置不生成投递
        PostActionEnum action = PostActionEnum.fromCode(type == null ? null : type.getPostAction());
        if (action == null || action == PostActionEnum.NONE) {
            return null;
        }
        // 2. 组装通用根节点
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("applyId", apply.getId());
        root.put("applyNo", apply.getApplyNo());
        root.put("typeCode", apply.getTypeCode());
        // 标题按申报单标题、项目名称、关联项目名依次兜底，预算申报没有项目名称也不能为空
        String title = apply.getTitle();
        if (StringUtils.isBlank(title)) {
            title = StringUtils.isBlank(apply.getProjectName()) ? apply.getBizProjectName() : apply.getProjectName();
        }
        root.put("title", title == null ? "" : title);
        // 3. 按动作组装业务数据
        if (action == PostActionEnum.CREATE_PROJECT) {
            root.put("data", buildCreateProjectData(apply));
            return root;
        }
        if (action == PostActionEnum.UPDATE_PROJECT_BUDGET) {
            root.put("data", buildBudgetData(apply, type));
            return root;
        }
        return null;
    }

    /**
     * 组装立项快照。
     *
     * @param apply 申报单
     * @return 立项业务数据
     */
    private Map<String, Object> buildCreateProjectData(ProjectApply apply) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectName", apply.getProjectName());
        data.put("description", apply.getDescription());
        data.put("leaderId", apply.getLeaderId());
        data.put("leaderName", apply.getLeaderName());
        data.put("collegeId", apply.getCollegeId());
        data.put("collegeName", apply.getCollegeName());
        data.put("budget", apply.getBudget());
        data.put("beginTime", formatDateTime(apply.getBeginTime()));
        data.put("endTime", formatDateTime(apply.getEndTime()));
        return data;
    }

    /**
     * 组装预算累加快照。
     *
     * @param apply 申报单
     * @param type  审批类型
     * @return 预算业务数据
     */
    private Map<String, Object> buildBudgetData(ProjectApply apply, ApprovalTypeVO type) {
        Map<String, Object> config = type == null ? null : type.getPostConfig();
        // 1. 按类型 post_config 取字段名，未配置使用默认字段
        String projectField = configText(config, "projectField", DEFAULT_PROJECT_FIELD);
        String amountField = configText(config, "amountField", DEFAULT_AMOUNT_FIELD);
        String budgetMode = configText(config, "budgetMode", DEFAULT_BUDGET_MODE);
        // 2. 从动态表单快照读取关联项目和金额
        Map<String, Object> formData = formSchemaCodec.readFormData(apply.getFormData());
        String projectId = textValue(formData.get(projectField));
        if (StringUtils.isBlank(projectId)) {
            projectId = apply.getBizProjectId();
        }
        if (StringUtils.isBlank(projectId)) {
            throw new ServiceException("预算申报缺少关联项目");
        }
        BigDecimal amount = parseAmount(formData.get(amountField));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("预算申报金额必须大于 0");
        }
        if (amount.scale() > 2) {
            throw new ServiceException("预算申报金额最多保留两位小数");
        }
        // 3. 写入预算累加数据快照
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", projectId);
        data.put("projectName", apply.getBizProjectName());
        data.put("amount", amount);
        data.put("adjustMode", budgetMode);
        data.put("createdBy", StringUtils.isBlank(apply.getCreatedBy()) ? "workflow" : apply.getCreatedBy());
        return data;
    }

    private String configText(Map<String, Object> config, String key, String defaultValue) {
        if (config == null) {
            return defaultValue;
        }
        String value = textValue(config.get(key));
        return StringUtils.isBlank(value) ? defaultValue : value;
    }

    private String textValue(Object value) {
        return value == null ? null : value.toString().trim();
    }

    private BigDecimal parseAmount(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        String text = value.toString().trim();
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw new ServiceException("预算申报金额格式不正确");
        }
    }

    private String formatDateTime(Date date) {
        if (date == null) {
            return null;
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
    }
}