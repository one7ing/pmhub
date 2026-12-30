package com.laigeoffer.pmhub.project.domain.vo.ledger;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 项目台账汇总 KPI（按当前登录人的数据范围统计）。
 *
 * @author pmhub
 */
@Data
public class LedgerStatsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 项目总数 */
    private Long total;

    /** 进行中项目数（runStage 1 与历史 2） */
    private Long doing;

    /** 已结项项目数（runStage 3） */
    private Long finished;

    /** 已终止项目数（runStage 9） */
    private Long terminated;

    /** 整体完成率（%）= 范围内已完成工作项 / 工作项总数；无工作项时为 0 */
    private BigDecimal overallProgress;

    /** 预算总额 */
    private BigDecimal budgetTotal;

    /** 已支出总额 */
    private BigDecimal spentTotal;

    /** 整体预算执行率（%）= 已支出 / 预算；预算为 0 时为 0 */
    private BigDecimal executeRate;

    /** 超支项目数（已支出 > 预算） */
    private Long overBudgetCount;
}