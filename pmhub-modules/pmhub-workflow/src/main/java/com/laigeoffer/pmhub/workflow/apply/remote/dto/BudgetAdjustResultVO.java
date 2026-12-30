package com.laigeoffer.pmhub.workflow.apply.remote.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * project 服务返回的预算落地结果。
 *
 * @author pmhub
 */
@Data
public class BudgetAdjustResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 调整记录 id */
    private String adjustId;

    /** 预算申报单 id */
    private String applyId;

    /** 预算申报编号 */
    private String applyNo;

    /** 关联项目 id */
    private String projectId;

    /** 关联项目名称 */
    private String projectName;

    /** 本次调整金额 */
    private BigDecimal amount;

    /** 调整前预算 */
    private BigDecimal beforeBudget;

    /** 调整后预算 */
    private BigDecimal afterBudget;

    /** 调整方式 */
    private String adjustMode;

    /** 创建人 */
    private String createdBy;

    /** 创建时间 */
    private Date createdTime;
}