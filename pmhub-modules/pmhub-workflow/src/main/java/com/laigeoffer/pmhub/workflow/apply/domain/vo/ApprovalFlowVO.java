package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 审批流配置的完整视图，配置页一次拿全。
 *
 * @author pmhub
 */
@Data
public class ApprovalFlowVO implements Serializable {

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

    private Date updatedTime;

    /** 按 seq 升序，已包含停用的节点 —— 配置页要能看到并重新启用它们 */
    private List<FlowNodeConfigVO> nodes = new ArrayList<>();

    /** 有没有在途的单子。有的话改配置只影响新提交的单子，前端据此给提示 */
    private Long pendingCount;
}
