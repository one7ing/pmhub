package com.laigeoffer.pmhub.project.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.project.domain.ProjectExpense;
import com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseItemSumVO;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

/**
 * 项目支出 Mapper。
 * <p>
 * 汇总一律走 SQL 的 SUM，不在内存里累加：
 * <ul>
 *   <li>表里可能有很多条，全查回来再累加既慢又占内存</li>
 *   <li>BigDecimal 在内存里累加容易写错（忘记 setScale、用了 double 中转）</li>
 *   <li>数据库的 decimal 求和是精确的，直接拿结果最可靠</li>
 * </ul>
 *
 * @author pmhub
 */
public interface ProjectExpenseMapper
        extends BaseMapperPlus<ProjectExpenseMapper, ProjectExpense, ProjectExpense> {

    /** 项目已支出总额。没有任何记录时返回 0（不是 null） */
    BigDecimal sumByProject(@Param("projectId") String projectId);

    /** 按科目分组汇总，只返回有支出的科目 */
    List<ExpenseItemSumVO> sumGroupByItem(@Param("projectId") String projectId);

    /**
     * 锁住项目行并取预算总额。
     * <p>
     * 为什么必须锁：BR-E-2 要求「单笔支出不得超过剩余」。如果不锁，两个请求
     * 同时读到剩余 1000、各登记 800，两条都插入成功，项目直接超支 600。
     * 加上 for update 之后同一项目的支出登记串行，判断和插入之间没有窗口。
     * <p>
     * 锁项目行而不是锁支出表：项目行天然是"这个项目"的聚合点，
     * 粒度最合适，也不会和别的项目的登记互相阻塞。
     */
    BigDecimal selectBudgetForUpdate(@Param("projectId") String projectId);
}
