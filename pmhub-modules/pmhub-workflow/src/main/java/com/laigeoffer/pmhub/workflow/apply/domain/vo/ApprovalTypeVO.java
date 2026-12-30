package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 审批类型视图，管理列表与配置详情共用。
 *
 * @author pmhub
 */
@Data
public class ApprovalTypeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String flowKey;

    private String flowName;

    /** 0 启用 1 停用 */
    private Integer status;

    private String remark;

    /** 动态表单字段定义 */
    private List<FormFieldDTO> formSchema = new ArrayList<>();

    /** 终审后动作 */
    private String postAction;

    /** 终审后动作参数 */
    private Map<String, Object> postConfig;

    /** 1 内置类型 */
    private Integer builtIn;

    /** 该类型审批中的申报单数 */
    private Long pendingCount;

    /** 该类型全部申报单数 */
    private Long applyCount;

    private Date updatedTime;

    /** 流程节点，仅配置详情返回 */
    private List<ApprovalFlowNode> nodes = new ArrayList<>();
}