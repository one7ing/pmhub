package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectExpense;
import com.laigeoffer.pmhub.project.domain.dto.ExpenseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetOverviewVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.BudgetSummaryVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseItemSumVO;
import com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseVO;
import com.laigeoffer.pmhub.project.enums.ProjectExpenseItemEnum;
import com.laigeoffer.pmhub.project.mapper.ProjectExpenseMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.service.IProjectExpenseService;
import com.laigeoffer.pmhub.project.service.ProjectAccessGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 支出登记与汇总实现。
 * <p>
 * 三个关键决定：
 * <ol>
 *   <li><b>超支校验必须在锁里做</b>：BR-E-2「单笔不超过剩余」如果写成
 *       「先查 SUM、再判断、再 insert」，两个并发请求会同时通过判断，
 *       结果项目超支。这里用 select ... for update 锁项目行，把三步压成串行。</li>
 *   <li><b>汇总一律 SQL SUM</b>：BR-E-7。内存里用 BigDecimal 累加容易漏 setScale，
 *       而数据库的 decimal 求和本身是精确的。</li>
 *   <li><b>执行率分母为 0 时返回 null</b>：预算还没填的项目很常见，
 *       返回 0% 会让人以为"一分钱没花"，返回 null 前端显示「—」才是准确的。</li>
 * </ol>
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements IProjectExpenseService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 已结题 */
    private static final int STAGE_FINISHED = 3;

    /** 已终止 */
    private static final int STAGE_TERMINATED = 9;

    private final ProjectExpenseMapper expenseMapper;
    private final ProjectMapper projectMapper;
    private final ProjectAccessGuard accessGuard;

    @Override
    public BudgetSummaryVO summary(String projectId) {
        ProjectScope scope = accessGuard.scope();
        Project project = accessGuard.requireProject(projectId);
        accessGuard.assertViewable(project, scope);
        return buildSummary(project);
    }

    @Override
    public PageInfo<ExpenseVO> page(int pageNum, int pageSize, String projectId, String itemCode) {
        ProjectScope scope = accessGuard.scope();
        LambdaQueryWrapper<ProjectExpense> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(projectId)) {
            Project project = accessGuard.requireProject(projectId);
            accessGuard.assertViewable(project, scope);
            wrapper.eq(ProjectExpense::getProjectId, projectId);
        } else if (!scope.isAll()) {
            // 不指定项目时按数据范围过滤。用子查询而不是 IN 列表，
            // 项目一多 IN 会很长，还要多一次往返
            wrapper.inSql(ProjectExpense::getProjectId, scopeSubQuery(scope));
        }
        wrapper.eq(StringUtils.isNotBlank(itemCode), ProjectExpense::getItemCode, itemCode);
        wrapper.orderByDesc(ProjectExpense::getExpenseDate)
                .orderByDesc(ProjectExpense::getCreatedTime);

        PageLimits.start(pageNum, pageSize);
        List<ProjectExpense> rows = expenseMapper.selectList(wrapper);
        PageInfo<ProjectExpense> raw = new PageInfo<>(rows);
        List<ExpenseVO> list = new ArrayList<>(rows.size());
        for (ProjectExpense row : rows) {
            list.add(toVO(row));
        }
        PageInfo<ExpenseVO> result = new PageInfo<>(list);
        result.setTotal(raw.getTotal());
        result.setPageNum(raw.getPageNum());
        result.setPageSize(raw.getPageSize());
        result.setPages(raw.getPages());
        return result;
    }

    /**
     * 登记支出。
     * <p>
     * 隔离级别显式降到 READ_COMMITTED，这条不是可选项：
     * 默认的 REPEATABLE READ 会在事务内第一次普通查询时就把快照钉住。
     * 并发两笔同时进来，第二笔虽然会阻塞在 {@code select ... for update} 上、
     * 等第一笔提交后才拿到锁，但它后面的 sum 仍走旧快照，
     * 看不到第一笔刚插进去的那行，于是两笔都通过，合计超预算。
     * 降到 READ_COMMITTED 后每次读都取最新已提交数据，配合项目行锁才真正串行。
     */
    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public String add(ExpenseSaveDTO dto) {
        LoginUser me = accessGuard.currentLoginUser();
        ProjectScope scope = accessGuard.scope();
        Project project = accessGuard.requireProject(dto.getProjectId());
        accessGuard.assertEditable(project, scope);
        assertCanRecord(project);

        ProjectExpenseItemEnum item = ProjectExpenseItemEnum.of(dto.getItemCode());
        if (item == null) {
            throw new ServiceException("支出科目不正确");
        }
        BigDecimal amount = normalizeAmount(dto.getAmount());

        // 锁项目行后再算剩余。这一步是整个方法的关键：
        // 不锁的话并发登记会绕过 BR-E-2
        BigDecimal budget = expenseMapper.selectBudgetForUpdate(project.getId());
        BigDecimal spent = safe(expenseMapper.sumByProject(project.getId()));
        BigDecimal remain = safe(budget).subtract(spent);
        if (budget != null && budget.compareTo(BigDecimal.ZERO) > 0 && amount.compareTo(remain) > 0) {
            // 只报总额剩余。原来带了「（差旅费 剩余 xxx 元）」，但科目预算表没做，
            // 括号里的数和总额一模一样，看着像每个科目各有一笔预算，反而误导
            throw new ServiceException(String.format("超出剩余预算，本次 %s 元，当前仅剩 %s 元",
                    amount.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    remain.setScale(2, RoundingMode.HALF_UP).toPlainString()));
        }

        ProjectExpense entity = new ProjectExpense();
        entity.setProjectId(project.getId());
        entity.setItemCode(item.getCode());
        entity.setAmount(amount);
        entity.setExpenseDate(parseDate(dto.getExpenseDate()));
        entity.setHandlerId(me.getUserId());
        entity.setHandlerName(accessGuard.displayName(me));
        entity.setRemark(dto.getRemark());
        entity.setCreatedBy(accessGuard.displayName(me));
        entity.setCreatedTime(new Date());
        expenseMapper.insert(entity);

        log.info("[经费] 项目 {} 登记{} {} 元，经办人 {}",
                project.getId(), item.getLabel(), amount.toPlainString(), entity.getHandlerName());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        LoginUser me = accessGuard.currentLoginUser();
        ProjectScope scope = accessGuard.scope();
        ProjectExpense entity = expenseMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("支出记录不存在或已删除");
        }
        Project project = accessGuard.requireProject(entity.getProjectId());
        accessGuard.assertEditable(project, scope);

        // BR-E-5：删除仅限本人，且项目未结题。
        // 结题后删支出等于篡改已提交的决算数据，必须走变更或后台修，
        // 不能让项目组自己抹掉
        if (!Objects.equals(entity.getHandlerId(), me.getUserId())) {
            throw new ServiceException("只能删除自己登记的支出");
        }
        assertCanRecord(project);
        expenseMapper.deleteById(id);
    }

    @Override
    public BudgetOverviewVO overview() {
        ProjectScope scope = accessGuard.scope();
        List<BudgetProjectVO> rows = projectMapper.selectBudgetSummary(null, null,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        enrichBudgetRows(rows);

        BigDecimal budgetTotal = BigDecimal.ZERO;
        BigDecimal spentTotal = BigDecimal.ZERO;
        long overBudgetCount = 0L;
        for (BudgetProjectVO row : rows) {
            budgetTotal = budgetTotal.add(row.getBudget());
            spentTotal = spentTotal.add(row.getSpent());
            if (Boolean.TRUE.equals(row.getOverBudget())) {
                overBudgetCount++;
            }
        }
        BudgetOverviewVO vo = new BudgetOverviewVO();
        vo.setProjectCount((long) rows.size());
        vo.setBudgetTotal(budgetTotal);
        vo.setSpentTotal(spentTotal);
        vo.setRemainTotal(budgetTotal.subtract(spentTotal));
        // 与单项目汇总一致：预算为 0 时不给 0%，返回空让前端显示「—」
        vo.setExecuteRate(budgetTotal.compareTo(BigDecimal.ZERO) > 0
                ? spentTotal.multiply(BigDecimal.valueOf(100)).divide(budgetTotal, 1, RoundingMode.HALF_UP)
                : null);
        vo.setOverBudgetCount(overBudgetCount);
        return vo;
    }

    @Override
    public PageInfo<BudgetProjectVO> pageByProject(int pageNum, int pageSize, String keyword, Long collegeId) {
        ProjectScope scope = accessGuard.scope();
        PageLimits.start(pageNum, pageSize);
        List<BudgetProjectVO> rows = projectMapper.selectBudgetSummary(
                StringUtils.isBlank(keyword) ? null : keyword.trim(),
                collegeId,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        PageInfo<BudgetProjectVO> page = new PageInfo<>(rows);
        enrichBudgetRows(page.getList());
        return page;
    }

    /**
     * 补齐预算行派生字段：预算/支出空值归 0，算剩余、执行率与超支标记。
     */
    private void enrichBudgetRows(List<BudgetProjectVO> rows) {
        if (rows == null) {
            return;
        }
        for (BudgetProjectVO row : rows) {
            BigDecimal budget = safe(row.getBudget());
            BigDecimal spent = safe(row.getSpent());
            BigDecimal remain = budget.subtract(spent);
            row.setBudget(budget);
            row.setSpent(spent);
            row.setRemain(remain);
            row.setOverBudget(remain.compareTo(BigDecimal.ZERO) < 0);
            row.setExecuteRate(budget.compareTo(BigDecimal.ZERO) > 0
                    ? spent.multiply(BigDecimal.valueOf(100)).divide(budget, 1, RoundingMode.HALF_UP)
                    : null);
        }
    }

    // ==================================================================

    private BudgetSummaryVO buildSummary(Project project) {
        BudgetSummaryVO vo = new BudgetSummaryVO();
        vo.setProjectId(project.getId());
        BigDecimal budget = safe(project.getBudget());
        BigDecimal spent = safe(expenseMapper.sumByProject(project.getId()));
        BigDecimal remain = budget.subtract(spent);

        vo.setBudget(budget);
        vo.setSpent(spent);
        vo.setRemain(remain);
        vo.setOverBudget(remain.compareTo(BigDecimal.ZERO) < 0);
        // 分母为 0 时不返回 0%，返回 null 让前端显示「—」：
        // 预算还没填的项目显示 0% 会让人误以为"一分没花"
        vo.setRate(budget.compareTo(BigDecimal.ZERO) > 0
                ? spent.multiply(BigDecimal.valueOf(100)).divide(budget, 1, RoundingMode.HALF_UP)
                : null);
        vo.setCanAdd(canRecord(project));

        List<ExpenseItemSumVO> sums = expenseMapper.sumGroupByItem(project.getId());
        Map<String, ExpenseItemSumVO> byCode = new HashMap<>();
        for (ExpenseItemSumVO sum : sums) {
            byCode.put(sum.getItemCode(), sum);
        }
        // 按枚举顺序输出，保证每次看到的科目顺序一致（前端不做二次排序）
        for (ProjectExpenseItemEnum item : ProjectExpenseItemEnum.values()) {
            ExpenseItemSumVO sum = byCode.get(item.getCode());
            if (sum == null || sum.getAmount() == null || sum.getAmount().compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            BudgetSummaryVO.Item row = new BudgetSummaryVO.Item();
            row.setItemCode(item.getCode());
            row.setItemName(item.getLabel());
            row.setSpent(sum.getAmount());
            row.setRatio(spent.compareTo(BigDecimal.ZERO) > 0
                    ? sum.getAmount().multiply(BigDecimal.valueOf(100)).divide(spent, 1, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO);
            vo.getItems().add(row);
        }
        return vo;
    }

    /** BR-E-4：已结题、已终止项目禁止登记支出 */
    private void assertCanRecord(Project project) {
        if (!canRecord(project)) {
            throw new ServiceException("项目已结题或已终止，不能登记支出");
        }
    }

    private boolean canRecord(Project project) {
        Integer stage = project.getRunStage();
        return stage == null || (stage != STAGE_FINISHED && stage != STAGE_TERMINATED);
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            throw new ServiceException("请填写支出金额");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("支出金额必须大于 0");
        }
        if (amount.scale() > 2) {
            throw new ServiceException("金额最多保留两位小数");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private Date parseDate(String text) {
        LocalDate date;
        if (StringUtils.isBlank(text)) {
            date = LocalDate.now();
        } else {
            try {
                date = LocalDate.parse(text.trim(), DATE_FMT);
            } catch (Exception e) {
                throw new ServiceException("日期格式不正确，应为 yyyy-MM-dd");
            }
        }
        if (date.isAfter(LocalDate.now())) {
            throw new ServiceException("支出日期不能晚于今天");
        }
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String scopeSubQuery(ProjectScope scope) {
        if (scope.isCollege()) {
            // 部门范围取登录态下发的部门集合，集合为空时返回空集
            if (scope.getDeptIds() == null || scope.getDeptIds().isEmpty()) {
                return "select id from pmhub_project where 1 = 0";
            }
            // 拼接 IN 条件，集合元素为后端计算的部门ID
            StringBuilder deptIn = new StringBuilder();
            for (Long deptId : scope.getDeptIds()) {
                if (deptId == null) {
                    continue;
                }
                if (deptIn.length() > 0) {
                    deptIn.append(",");
                }
                deptIn.append(deptId);
            }
            // 没有任何有效部门时按空集处理
            if (deptIn.length() == 0) {
                return "select id from pmhub_project where 1 = 0";
            }
            return "select id from pmhub_project where deleted = 0 and college_id in (" + deptIn + ")";
        }
        Long userId = scope.getUserId();
        if (userId == null) {
            return "select id from pmhub_project where 1 = 0";
        }
        return "select id from pmhub_project where deleted = 0 and (user_id = " + userId
                + " or advisor_id = " + userId
                + " or id in (select pt_id from pmhub_project_member where user_id = " + userId + "))";
    }

    private ExpenseVO toVO(ProjectExpense row) {
        ExpenseVO vo = new ExpenseVO();
        vo.setId(row.getId());
        vo.setProjectId(row.getProjectId());
        vo.setItemCode(row.getItemCode());
        vo.setItemName(ProjectExpenseItemEnum.labelOf(row.getItemCode()));
        vo.setAmount(row.getAmount());
        vo.setExpenseDate(row.getExpenseDate());
        vo.setHandlerId(row.getHandlerId());
        vo.setHandlerName(row.getHandlerName());
        vo.setRemark(row.getRemark());
        vo.setCreatedTime(row.getCreatedTime());
        return vo;
    }
}
