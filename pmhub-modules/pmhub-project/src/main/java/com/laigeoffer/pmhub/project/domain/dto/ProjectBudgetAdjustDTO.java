package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 预算落地调整入参，由 pmhub-workflow 审批通过后经内部接口传入。
 *
 * @author pmhub
 */
@Data
public class ProjectBudgetAdjustDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 预算申报单 id */
    private String applyId;

    /** 预算申报编号 */
    private String applyNo;

    /** 要调整预算的项目 id */
    private String projectId;

    /** 本次调整金额，必须大于 0 且最多两位小数 */
    private BigDecimal amount;

    /** 调整方式，目前仅支持 ADD */
    private String adjustMode;

    /** 操作人 */
    private String createdBy;
}