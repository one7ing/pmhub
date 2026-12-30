package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 审批类型启停入参。
 *
 * @author pmhub
 */
@Data
public class ApprovalTypeStatusDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 0 启用 1 停用 */
    private Integer status;
}