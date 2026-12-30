package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.enums.ProjectTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectMember;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerDetailVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerExportVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerItemVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerStatsVO;
import com.laigeoffer.pmhub.project.enums.ProjectRunStageEnum;
import com.laigeoffer.pmhub.project.mapper.ProjectExpenseMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import com.laigeoffer.pmhub.project.service.IProjectLedgerService;
import com.laigeoffer.pmhub.project.service.ProjectScopeResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 项目台账实现：跨项目汇总（由数据范围控制可见项目）+ 单项目只读台账摘要。
 * <p>
 * 口径：
 * <ul>
 *   <li>完成度 = 工作项完成率（已完成 / 总数），项目还没有工作项时记 0，不使用阶段默认进度；</li>
 *   <li>预算执行率 = 已支出 / 预算 × 100，预算为 0 或空时记 0；</li>
 *   <li>进行中 = runStage ∈ (1,2)，已结项 = 3，已终止 = 9。</li>
 * </ul>
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectLedgerServiceImpl implements IProjectLedgerService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int RATE_SCALE = 2;
    private static final String DATE_PATTERN = "yyyy-MM-dd";

    private final ProjectMapper projectMapper;
    private final ProjectExpenseMapper expenseMapper;
    private final ProjectMemberMapper memberMapper;
    private final ProjectTaskMapper taskMapper;
    private final ProjectScopeResolver scopeResolver;

    @Override
    public PageInfo<LedgerItemVO> pageLedger(int pageNum, int pageSize, String keyword, Integer runStage,
                                            String leaderName, Long collegeId) {
        ProjectScope scope = scopeResolver.resolve();
        PageLimits.start(pageNum, pageSize);
        List<LedgerItemVO> list = projectMapper.selectLedger(trimToNull(keyword), runStage,
                trimToNull(leaderName), collegeId,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        PageInfo<LedgerItemVO> page = new PageInfo<>(list);
        enrich(page.getList());
        return page;
    }

    @Override
    public List<LedgerExportVO> exportLedger(String keyword, Integer runStage, String leaderName, Long collegeId) {
        ProjectScope scope = scopeResolver.resolve();
        // 导出走同一个查询、同一个数据范围：能看多少就能导多少，不会多出一行
        List<LedgerItemVO> list = projectMapper.selectLedger(trimToNull(keyword), runStage,
                trimToNull(leaderName), collegeId,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        enrich(list);
        SimpleDateFormat formatter = new SimpleDateFormat(DATE_PATTERN);
        List<LedgerExportVO> result = new ArrayList<>(list.size());
        for (LedgerItemVO item : list) {
            LedgerExportVO row = new LedgerExportVO();
            row.setProjectCode(item.getProjectCode());
            row.setProjectName(item.getProjectName());
            row.setCollegeName(item.getCollegeName());
            row.setLeaderName(item.getLeaderName());
            row.setBudget(item.getBudget());
            row.setSpent(item.getSpent());
            row.setExecuteRate(item.getExecuteRate());
            row.setWorkItemProgress(item.getWorkItemDone() + "/" + item.getWorkItemTotal());
            row.setProgress(item.getProgress());
            row.setRunStageName(item.getRunStageName());
            row.setBeginTime(item.getBeginTime() == null ? "" : formatter.format(item.getBeginTime()));
            row.setEndTime(item.getEndTime() == null ? "" : formatter.format(item.getEndTime()));
            result.add(row);
        }
        return result;
    }

    @Override
    public LedgerDetailVO detail(String projectId) {
        if (projectId == null || projectId.trim().isEmpty()) {
            throw new ServiceException("项目id不能为空");
        }
        Project project = projectMapper.selectById(projectId);
        if (project == null || Integer.valueOf(1).equals(project.getDeleted())) {
            throw new ServiceException("项目不存在或已删除");
        }
        ProjectScope scope = scopeResolver.resolve();
        if (!canView(project, scope)) {
            throw new ServiceException("无权查看该项目");
        }

        // 复用列表同一套派生逻辑，避免详情与列表口径不一致
        LedgerItemVO derived = new LedgerItemVO();
        derived.setProjectId(project.getId());
        derived.setProjectCode(project.getProjectCode());
        derived.setProjectName(project.getProjectName());
        derived.setLeaderName(project.getLeaderName());
        derived.setCollegeId(project.getCollegeId());
        derived.setCollegeName(project.getCollegeName());
        derived.setBudget(project.getBudget());
        BigDecimal spent = expenseMapper.sumByProject(project.getId());
        derived.setSpent(spent == null ? BigDecimal.ZERO : spent);
        derived.setRunStage(project.getRunStage());
        derived.setProgress(BigDecimal.ZERO);
        derived.setBeginTime(project.getCloseBeginTime());
        derived.setEndTime(project.getCloseEndTime());
        derived.setPlanFinishTime(project.getPlanFinishTime());
        derived.setFinishTime(project.getFinishTime());
        enrich(java.util.Collections.singletonList(derived));

        LedgerDetailVO vo = new LedgerDetailVO();
        vo.setProjectId(project.getId());
        vo.setProjectCode(project.getProjectCode());
        vo.setProjectName(project.getProjectName());
        vo.setDescription(project.getDescription());
        vo.setLeaderName(project.getLeaderName());
        vo.setCollegeId(project.getCollegeId());
        vo.setCollegeName(project.getCollegeName());
        vo.setBudget(derived.getBudget());
        vo.setSpent(derived.getSpent());
        vo.setExecuteRate(derived.getExecuteRate());
        vo.setRunStage(derived.getRunStage());
        vo.setRunStageName(derived.getRunStageName());
        vo.setProgress(derived.getProgress());
        vo.setWorkItemTotal(derived.getWorkItemTotal());
        vo.setWorkItemDone(derived.getWorkItemDone());
        vo.setBeginTime(project.getCloseBeginTime());
        vo.setEndTime(project.getCloseEndTime());
        vo.setPlanFinishTime(project.getPlanFinishTime());
        vo.setFinishTime(project.getFinishTime());
        vo.setCreatedTime(project.getCreatedTime());
        vo.setCanEdit(canEditProject(project, scope));
        return vo;
    }

    @Override
    public LedgerStatsVO stats() {
        ProjectScope scope = scopeResolver.resolve();
        List<LedgerItemVO> list = projectMapper.selectLedger(null, null, null, null,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        enrich(list);

        long doing = 0L;
        long finished = 0L;
        long terminated = 0L;
        long overBudget = 0L;
        long workTotal = 0L;
        long workDone = 0L;
        BigDecimal budgetTotal = BigDecimal.ZERO;
        BigDecimal spentTotal = BigDecimal.ZERO;
        for (LedgerItemVO item : list) {
            Integer stage = item.getRunStage();
            if (isDoing(stage)) {
                doing++;
            } else if (ProjectRunStageEnum.FINISHED.getCode().equals(stage)) {
                finished++;
            } else if (ProjectRunStageEnum.TERMINATED.getCode().equals(stage)) {
                terminated++;
            }
            budgetTotal = budgetTotal.add(nullToZero(item.getBudget()));
            spentTotal = spentTotal.add(nullToZero(item.getSpent()));
            if (item.getSpent().compareTo(nullToZero(item.getBudget())) > 0) {
                overBudget++;
            }
            workTotal += item.getWorkItemTotal();
            workDone += item.getWorkItemDone();
        }
        LedgerStatsVO vo = new LedgerStatsVO();
        vo.setTotal((long) list.size());
        vo.setDoing(doing);
        vo.setFinished(finished);
        vo.setTerminated(terminated);
        vo.setBudgetTotal(budgetTotal);
        vo.setSpentTotal(spentTotal);
        vo.setExecuteRate(percent(spentTotal, budgetTotal));
        vo.setOverallProgress(percent(BigDecimal.valueOf(workDone), BigDecimal.valueOf(workTotal)));
        vo.setOverBudgetCount(overBudget);
        return vo;
    }

    /**
     * 补齐派生字段：工作项完成数/完成率、执行率、阶段名称。
     */
    private void enrich(List<LedgerItemVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        applyTaskProgress(list);
        for (LedgerItemVO item : list) {
            item.setBudget(nullToZero(item.getBudget()));
            item.setSpent(nullToZero(item.getSpent()));
            item.setExecuteRate(percent(item.getSpent(), item.getBudget()));
            item.setRunStageName(ProjectRunStageEnum.getLabelByCode(item.getRunStage()));
            if (item.getProgress() == null) {
                item.setProgress(BigDecimal.ZERO);
            }
        }
    }

    /**
     * 工作项完成情况：一次查出所有项目的任务状态，避免列表里逐条 count 造成 N+1；
     * 完成度只按工作项完成率计算，没有工作项的项目固定为 0%。
     */
    private void applyTaskProgress(List<LedgerItemVO> list) {
        Map<String, long[]> stat = new HashMap<>();
        List<String> projectIds = new ArrayList<>();
        for (LedgerItemVO item : list) {
            // 先统一归零，避免继续沿用项目表上的阶段默认进度
            item.setWorkItemTotal(0);
            item.setWorkItemDone(0);
            item.setProgress(BigDecimal.ZERO);
            if (item.getProjectId() != null) {
                projectIds.add(item.getProjectId());
            }
        }
        if (!projectIds.isEmpty()) {
            List<ProjectTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ProjectTask>()
                    .in(ProjectTask::getProjectId, projectIds)
                    .eq(ProjectTask::getDeleted, 0)
                    .select(ProjectTask::getProjectId, ProjectTask::getStatus));
            for (ProjectTask task : tasks) {
                long[] counter = stat.computeIfAbsent(task.getProjectId(), k -> new long[2]);
                counter[0]++;
                if (ProjectTaskStatusEnum.FINISHED.getStatus().equals(task.getStatus())) {
                    counter[1]++;
                }
            }
        }
        for (LedgerItemVO item : list) {
            long[] counter = stat.get(item.getProjectId());
            if (counter == null || counter[0] == 0) {
                continue;
            }
            item.setWorkItemTotal((int) counter[0]);
            item.setWorkItemDone((int) counter[1]);
            item.setProgress(percent(BigDecimal.valueOf(counter[1]), BigDecimal.valueOf(counter[0])));
        }
    }

    private boolean isDoing(Integer runStage) {
        return ProjectRunStageEnum.DOING.getCode().equals(runStage)
                || ProjectRunStageEnum.MID_PASSED.getCode().equals(runStage);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /**
     * 百分比（0-100 之外不截断，超支时执行率会大于 100），保留两位小数。
     */
    private BigDecimal percent(BigDecimal numerator, BigDecimal denominator) {
        if (numerator == null || denominator == null || denominator.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return numerator.multiply(HUNDRED).divide(denominator, RATE_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 能不能看这个项目：先看数据范围（全校/本部门），再看是不是负责人、导师或成员。
     */
    private boolean canView(Project project, ProjectScope scope) {
        if (scope.coversCollege(project.getCollegeId())) {
            return true;
        }
        Long userId = scope.getUserId();
        if (userId == null) {
            return false;
        }
        if (userId.equals(project.getUserId()) || userId.equals(project.getAdvisorId())) {
            return true;
        }
        return isLeaderOrMember(project, userId);
    }

    private boolean isLeaderOrMember(Project project, Long userId) {
        if (userId == null) {
            return false;
        }
        if (userId.equals(project.getUserId())) {
            return true;
        }
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getPtId, project.getId())
                .eq(ProjectMember::getUserId, userId));
        return count != null && count > 0;
    }

    /**
     * 能否参与项目执行（任务、文件、成员）：负责人、导师、成员或系统管理员。
     */
    private boolean canEditProject(Project project, ProjectScope scope) {
        Long userId = scope.getUserId();
        if (userId != null
                && (userId.equals(project.getUserId())
                || userId.equals(project.getAdvisorId())
                || isLeaderOrMember(project, userId))) {
            return true;
        }
        try {
            com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser admin =
                    SecurityUtils.getLoginUser().getUser();
            return admin != null && admin.isAdmin();
        } catch (Exception e) {
            return false;
        }
    }
}