package com.laigeoffer.pmhub.project.domain.vo.budget;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 预算汇总页按项目聚合的一行。
 *
 * @author pmhub
 */
@Data
public class BudgetProjectVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String projectId;

    private String projectCode;

    private String projectName;

    private String leaderName;

    private Long collegeId;

    private String collegeName;

    /** 预算总额，NULL 按 0 处理 */
    private BigDecimal budget;

    /** 已支出合计，无支出为 0 */
    private BigDecimal spent;

    /** 剩余预算 = 预算 - 已支出，可为负 */
    private BigDecimal remain;

    /** 执行率（%），预算为 0 时为空（前端显示 —） */
    private BigDecimal executeRate;

    /** 是否超支（已支出 > 预算） */
    private Boolean overBudget;
}