package com.laigeoffer.pmhub.workflow.apply.remote.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 调 project 服务追加预算的入参，与 project 侧同名 DTO 字段保持一致。
 *
 * @author pmhub
 */
@Data
public class BudgetAdjustDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 预算申报单 id */
    private String applyId;

    /** 预算申报编号 */
    private String applyNo;

    /** 关联项目 id */
    private String projectId;

    /** 本次追加金额 */
    private BigDecimal amount;

    /** 调整方式，目前仅 ADD */
    private String adjustMode;

    /** 操作人 */
    private String createdBy;
}