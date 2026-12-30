package com.laigeoffer.pmhub.project.domain.vo.budget;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 经费执行汇总。
 * <p>
 * 只有「预算总额」和「已支出」，没有科目预算——科目预算表在这一版里砍掉了
 * （理由见 pmhub_project_expense 的建表注释）。分科目只展示「花了多少」。
 *
 * @author pmhub
 */
@Data
public class BudgetSummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String projectId;

    /** 项目预算总额，来自 pmhub_project.budget */
    private BigDecimal budget;

    /** 已支出总额，SQL 的 SUM 结果 */
    private BigDecimal spent;

    /** 剩余 = 预算 - 已支出，可能为负（超支） */
    private BigDecimal remain;

    /** 执行率，百分比，保留一位小数。预算为 0 时返回 null 表示"不适用" */
    private BigDecimal rate;

    /** 是否超支 */
    private Boolean overBudget;

    /** 项目是否还可以登记支出（已结题/已终止就不能了） */
    private Boolean canAdd;

    /** 分科目支出。只包含有支出的科目 */
    private List<Item> items = new ArrayList<>();

    @Data
    public static class Item implements Serializable {

        private static final long serialVersionUID = 1L;

        private String itemCode;

        private String itemName;

        private BigDecimal spent;

        /** 该科目占总支出比例，百分比 */
        private BigDecimal ratio;
    }
}
