package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 审批类型保存入参。
 *
 * @author pmhub
 */
@Data
public class ApprovalTypeSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 空为新建，有值为修改 */
    private Long id;

    /** 类型编码，新建必填，创建后不可修改 */
    private String flowKey;

    /** 类型名称 */
    private String flowName;

    /** 0 启用 1 停用，默认 0 */
    private Integer status;

    /** 动态表单字段定义 */
    private List<FormFieldDTO> formSchema = new ArrayList<>();

    /** 终审后动作，默认 NONE */
    private String postAction;

    /** 终审后动作参数，随 postAction 校验 */
    private Map<String, Object> postConfig;

    /** 备注 */
    private String remark;
}