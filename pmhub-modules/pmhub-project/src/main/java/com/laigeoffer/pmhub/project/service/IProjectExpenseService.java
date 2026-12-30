package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.dto.ExpenseSaveDTO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetOverviewVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetSummaryVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseVO;

/**
 * 项目经费执行：支出登记与汇总。
 * <p>
 * 这一版只做「预算总额 + 支出流水」，没有科目预算表。
 * 科目是固定的五类（见 ProjectExpenseItemEnum），为它建表等于给每个项目
 * 复制五行常量，而"每个科目分多少预算"目前没有需求。
 *
 * @author pmhub
 */
public interface IProjectExpenseService {

    /** 经费汇总：预算、已支出、剩余、执行率、分科目 */
    BudgetSummaryVO summary(String projectId);

    /** 支出分页 */
    PageInfo<ExpenseVO> page(int pageNum, int pageSize, String projectId, String itemCode);

    /** 登记支出 */
    String add(ExpenseSaveDTO dto);

    /** 删除支出。只有本人登记且项目未结题时可以删 */
    void delete(String id);

    /** 预算汇总 KPI：按数据范围统计总预算、累计支出、剩余、整体执行率、超支项目数 */
    BudgetOverviewVO overview();

    /** 按项目聚合的预算汇总分页，支持项目名/编号搜索与部门筛选 */
    PageInfo<BudgetProjectVO> pageByProject(int pageNum, int pageSize, String keyword, Long collegeId);
}
