package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 承担部门下拉选项。
 *
 * @author pmhub
 */
@Data
public class ApprovalDeptOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 部门 id */
    private Long deptId;

    /** 部门名称 */
    private String deptName;
}