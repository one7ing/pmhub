package com.laigeoffer.pmhub.project.service.impl;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.dto.ExpenseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetOverviewVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetSummaryVO;
import com.laigeoffer.pmhub.project.mapper.ProjectExpenseMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.service.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 预算汇总（跨项目 overview / 按项目分页）与单项目支出边界测试。
 */
@ExtendWith(MockitoExtension.class)
class ExpenseServiceImplTest {

    @Mock
    private ProjectExpenseMapper expenseMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectAccessGuard accessGuard;
    @InjectMocks
    private ExpenseServiceImpl expenseService;

    private ProjectScope scope(String type, Long userId, Long collegeId) {
        ProjectScope scope = new ProjectScope();
        scope.setScopeType(type);
        scope.setUserId(userId);
        scope.setCollegeId(collegeId);
        scope.setDeptIds(collegeId == null ? Collections.emptySet() : Collections.singleton(collegeId));
        return scope;
    }

    private BudgetProjectVO row(String id, String budget, String spent) {
        BudgetProjectVO vo = new BudgetProjectVO();
        vo.setProjectId(id);
        vo.setBudget(budget == null ? null : new BigDecimal(budget));
        vo.setSpent(spent == null ? null : new BigDecimal(spent));
        return vo;
    }

    // ---------------- overview ----------------

    @Test
    void overviewAllScopeShouldAggregateBudgetSpentAndOverBudget() {
        when(accessGuard.scope()).thenReturn(scope("ALL", 1L, null));
        when(projectMapper.selectBudgetSummary(null, null, "ALL", 1L, Collections.emptySet()))
                .thenReturn(new ArrayList<>(Arrays.asList(row("p1", "1000", "250.5"), row("p2", "500", "600"))));

        BudgetOverviewVO vo = expenseService.overview();

        assertEquals(2L, vo.getProjectCount());
        assertEquals(0, new BigDecimal("1500").compareTo(vo.getBudgetTotal()));
        assertEquals(0, new BigDecimal("850.5").compareTo(vo.getSpentTotal()));
        assertEquals(0, new BigDecimal("649.5").compareTo(vo.getRemainTotal()));
        // 850.5 / 1500 * 100 = 56.7
        assertEquals(0, new BigDecimal("56.7").compareTo(vo.getExecuteRate()));
        assertEquals(1L, vo.getOverBudgetCount());
    }

    @Test
    void overviewCollegeScopeShouldPassCollegeIdAndUserIdToMapper() {
        when(accessGuard.scope()).thenReturn(scope("COLLEGE", 8L, 20L));
        when(projectMapper.selectBudgetSummary(null, null, "COLLEGE", 8L, Collections.singleton(20L)))
                .thenReturn(Collections.singletonList(row("p1", "100", "0")));

        BudgetOverviewVO vo = expenseService.overview();

        verify(projectMapper).selectBudgetSummary(null, null, "COLLEGE", 8L, Collections.singleton(20L));
        assertEquals(1L, vo.getProjectCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getExecuteRate()));
    }

    @Test
    void overviewCollegeLeaderWithoutCollegeShouldReturnEmptyWithoutError() {
        when(accessGuard.scope()).thenReturn(scope("COLLEGE", 8L, null));
        when(projectMapper.selectBudgetSummary(null, null, "COLLEGE", 8L, Collections.emptySet()))
                .thenReturn(new ArrayList<>());

        BudgetOverviewVO vo = expenseService.overview();

        assertEquals(0L, vo.getProjectCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getBudgetTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getSpentTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getRemainTotal()));
        assertNull(vo.getExecuteRate(), "无项目/预算为 0 时执行率应为空，前端展示 —");
        assertEquals(0L, vo.getOverBudgetCount());
    }

    @Test
    void overviewSelfScopeWithZeroBudgetShouldReturnNullRateAndNoOverBudget() {
        when(accessGuard.scope()).thenReturn(scope("SELF", 30L, null));
        when(projectMapper.selectBudgetSummary(null, null, "SELF", 30L, Collections.emptySet()))
                .thenReturn(Collections.singletonList(row("p1", null, null)));

        BudgetOverviewVO vo = expenseService.overview();

        assertEquals(1L, vo.getProjectCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getBudgetTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getSpentTotal()));
        assertNull(vo.getExecuteRate());
        assertEquals(0L, vo.getOverBudgetCount());
    }

    @Test
    void overviewNullBudgetRowsShouldBeTreatedAsZeroBeforeAggregation() {
        when(accessGuard.scope()).thenReturn(scope("ALL", 1L, null));
        when(projectMapper.selectBudgetSummary(null, null, "ALL", 1L, Collections.emptySet()))
                .thenReturn(new ArrayList<>(Arrays.asList(row("p1", null, "0"), row("p2", "200", null))));

        BudgetOverviewVO vo = expenseService.overview();

        // 预算 200，支出 0 → 执行率 0.0，且 budget 不能为 null 导致 NPE
        assertEquals(0, new BigDecimal("200").compareTo(vo.getBudgetTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getSpentTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getExecuteRate()));
        assertEquals(0L, vo.getOverBudgetCount());
    }

    // ---------------- pageByProject ----------------

    @Test
    void pageByProjectShouldTrimKeywordAndEnrichEachRow() {
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(projectMapper.selectBudgetSummary(eq("实验"), eq(9L), eq("SELF"), eq(5L), eq(Collections.emptySet())))
                .thenReturn(new ArrayList<>(Arrays.asList(row("p1", "100", "150"), row("p2", "0", "10"))));

        PageInfo<BudgetProjectVO> page = expenseService.pageByProject(1, 10, "  实验  ", 9L);

        assertEquals(2, page.getList().size());
        BudgetProjectVO over = page.getList().get(0);
        assertEquals(0, new BigDecimal("-50").compareTo(over.getRemain()));
        assertTrue(over.getOverBudget());
        assertEquals(0, new BigDecimal("150.0").compareTo(over.getExecuteRate()));

        BudgetProjectVO zeroBudget = page.getList().get(1);
        assertEquals(0, new BigDecimal("-10").compareTo(zeroBudget.getRemain()));
        assertTrue(zeroBudget.getOverBudget());
        assertNull(zeroBudget.getExecuteRate(), "预算为 0 时执行率应为 null");
    }

    @Test
    void pageByProjectShouldNormalizeBlankKeywordToNull() {
        when(accessGuard.scope()).thenReturn(scope("ALL", 1L, null));
        when(projectMapper.selectBudgetSummary(eq(null), eq(null), eq("ALL"), eq(1L), eq(Collections.emptySet())))
                .thenReturn(new ArrayList<>());

        PageInfo<BudgetProjectVO> page = expenseService.pageByProject(1, 10, "   ", null);

        assertTrue(page.getList().isEmpty());
        verify(projectMapper).selectBudgetSummary(null, null, "ALL", 1L, Collections.emptySet());
    }

    // ---------------- summary ----------------

    @Test
    void summaryWithZeroBudgetShouldReturnNullRate() {
        Project project = new Project();
        project.setId("p1");
        project.setBudget(BigDecimal.ZERO);
        project.setRunStage(1);
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(accessGuard.requireProject("p1")).thenReturn(project);
        when(expenseMapper.sumByProject("p1")).thenReturn(BigDecimal.ZERO);
        when(expenseMapper.sumGroupByItem("p1")).thenReturn(Collections.emptyList());

        BudgetSummaryVO vo = expenseService.summary("p1");

        assertNull(vo.getRate());
        assertFalse(vo.getOverBudget());
        assertTrue(vo.getCanAdd());
        verify(accessGuard).assertViewable(eq(project), any(ProjectScope.class));
    }

    // ---------------- add / delete ----------------

    @Test
    void addShouldRejectAmountExceedingRemain() {
        Project project = new Project();
        project.setId("p1");
        project.setRunStage(1);
        when(accessGuard.currentLoginUser()).thenReturn(new com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser());
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(accessGuard.requireProject("p1")).thenReturn(project);
        when(expenseMapper.selectBudgetForUpdate("p1")).thenReturn(new BigDecimal("1000"));
        when(expenseMapper.sumByProject("p1")).thenReturn(new BigDecimal("900"));
        ExpenseSaveDTO dto = new ExpenseSaveDTO();
        dto.setProjectId("p1");
        dto.setItemCode("TRAVEL");
        dto.setAmount(new BigDecimal("200"));

        ServiceException ex = assertThrows(ServiceException.class, () -> expenseService.add(dto));

        assertTrue(ex.getMessage().contains("超出剩余预算"));
        verify(expenseMapper, never()).insert(any());
    }

    @Test
    void addShouldRejectFinishedOrTerminatedProject() {
        Project project = new Project();
        project.setId("p1");
        project.setRunStage(3);
        when(accessGuard.currentLoginUser()).thenReturn(new com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser());
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(accessGuard.requireProject("p1")).thenReturn(project);
        ExpenseSaveDTO dto = new ExpenseSaveDTO();
        dto.setProjectId("p1");
        dto.setItemCode("TRAVEL");
        dto.setAmount(new BigDecimal("10"));

        ServiceException ex = assertThrows(ServiceException.class, () -> expenseService.add(dto));

        assertTrue(ex.getMessage().contains("不能登记支出"));
        verify(expenseMapper, never()).selectBudgetForUpdate(anyString());
    }

    @Test
    void addShouldRejectNonPositiveAmountAndUnknownItem() {
        Project project = new Project();
        project.setId("p1");
        project.setRunStage(1);
        when(accessGuard.currentLoginUser()).thenReturn(new com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser());
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(accessGuard.requireProject("p1")).thenReturn(project);

        ExpenseSaveDTO badItem = new ExpenseSaveDTO();
        badItem.setProjectId("p1");
        badItem.setItemCode("NOT_EXIST");
        badItem.setAmount(new BigDecimal("1"));
        assertThrows(ServiceException.class, () -> expenseService.add(badItem));

        ExpenseSaveDTO badAmount = new ExpenseSaveDTO();
        badAmount.setProjectId("p1");
        badAmount.setItemCode("TRAVEL");
        badAmount.setAmount(BigDecimal.ZERO);
        assertThrows(ServiceException.class, () -> expenseService.add(badAmount));

        verify(expenseMapper, never()).insert(any());
    }

    @Test
    void deleteShouldRejectOthersExpenseAndFinishedProject() {
        com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser me =
                new com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser();
        me.setUserId(5L);
        when(accessGuard.currentLoginUser()).thenReturn(me);
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        com.laigeoffer.pmhub.project.domain.ProjectExpense other =
                new com.laigeoffer.pmhub.project.domain.ProjectExpense();
        other.setId("e1");
        other.setProjectId("p1");
        other.setHandlerId(6L);
        when(expenseMapper.selectById("e1")).thenReturn(other);

        ServiceException ex = assertThrows(ServiceException.class, () -> expenseService.delete("e1"));
        assertTrue(ex.getMessage().contains("只能删除自己"));

        other.setHandlerId(5L);
        Project finished = new Project();
        finished.setId("p1");
        finished.setRunStage(9);
        when(accessGuard.requireProject("p1")).thenReturn(finished);
        ServiceException ex2 = assertThrows(ServiceException.class, () -> expenseService.delete("e1"));
        assertTrue(ex2.getMessage().contains("不能登记支出"));
        verify(expenseMapper, never()).deleteById(anyString());
    }

    @Test
    void deleteShouldRejectMissingRecord() {
        when(expenseMapper.selectById("nope")).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> expenseService.delete("nope"));

        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void pageWithoutProjectUnderSelfScopeShouldUseSubQueryFilter() {
        when(accessGuard.scope()).thenReturn(scope("SELF", 5L, null));
        when(expenseMapper.selectList(any())).thenReturn(new ArrayList<>());

        PageInfo<com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseVO> page =
                expenseService.page(1, 10, null, null);

        assertTrue(page.getList().isEmpty());
        verify(accessGuard, never()).requireProject(anyString());
    }
}