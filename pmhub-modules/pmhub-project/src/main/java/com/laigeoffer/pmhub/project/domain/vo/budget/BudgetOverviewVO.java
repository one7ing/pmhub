package com.laigeoffer.pmhub.project.domain.vo.budget;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 预算汇总页 KPI（按当前登录人的数据范围统计）。
 *
 * @author pmhub
 */
@Data
public class BudgetOverviewVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 范围内项目数 */
    private Long projectCount;

    /** 预算总额 */
    private BigDecimal budgetTotal;

    /** 累计支出 */
    private BigDecimal spentTotal;

    /** 剩余预算 */
    private BigDecimal remainTotal;

    /** 整体执行率（%），预算总额为 0 时为空 */
    private BigDecimal executeRate;

    /** 超支项目数 */
    private Long overBudgetCount;
}