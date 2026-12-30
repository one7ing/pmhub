package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.TcPlanCase;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.TcReportPlan;
import com.laigeoffer.pmhub.project.domain.TcWorkItemLink;
import com.laigeoffer.pmhub.project.domain.dto.TestReportSaveDTO;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportPlanMapper;
import com.laigeoffer.pmhub.project.mapper.TcWorkItemLinkMapper;
import com.laigeoffer.pmhub.project.service.ITestReportService;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestReportTemplateService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 测试报告实现：只保存报告定义，所有统计数字打开详情时按关联计划实时聚合。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TestReportServiceImpl implements ITestReportService {

    private static final String[] PRIORITY_LABELS = {"最高", "较高", "普通", "较低", "最低"};

    private final TcReportMapper reportMapper;
    private final TcReportPlanMapper reportPlanMapper;
    private final TcPlanMapper planMapper;
    private final TcPlanCaseMapper planCaseMapper;
    private final TcWorkItemLinkMapper linkMapper;
    private final ProjectMapper projectMapper;
    private final TestReportTemplateService templateService;
    private final TestWorkItemLinkService linkService;
    private final TestAccessGuard accessGuard;

    @Override
    public PageInfo<TcReport> pageReports(int pageNum, int pageSize, String projectId, String keyword, String sort) {
        int safePageNum = Math.max(1, pageNum);
        int safePageSize = Math.min(200, Math.max(1, pageSize));
        LambdaQueryWrapper<TcReport> qw = new LambdaQueryWrapper<TcReport>().eq(TcReport::getDeleted, 0);
        if (projectId != null && !projectId.isBlank()) {
            qw.eq(TcReport::getProjectId, projectId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.like(TcReport::getName, keyword.trim());
        }
        if ("createdTimeAsc".equalsIgnoreCase(sort)) {
            qw.orderByAsc(TcReport::getCreatedTime);
        } else {
            qw.orderByDesc(TcReport::getCreatedTime);
        }
        PageHelper.startPage(safePageNum, safePageSize);
        List<TcReport> list = reportMapper.selectList(qw);
        PageInfo<TcReport> page = new PageInfo<>(list);
        for (TcReport report : page.getList()) {
            List<TcReportPlan> links = reportPlanMapper.selectList(new LambdaQueryWrapper<TcReportPlan>()
                    .eq(TcReportPlan::getReportId, report.getId()));
            List<String> planIds = new ArrayList<>();
            List<String> planNames = new ArrayList<>();
            if (links != null) {
                for (TcReportPlan link : links) {
                    planIds.add(link.getPlanId());
                    planNames.add(link.getPlanName());
                }
            }
            report.setPlanIds(planIds);
            report.setPlanNames(planNames);
            if (report.getProjectId() != null) {
                Project project = projectMapper.selectById(report.getProjectId());
                report.setProjectName(project == null ? null : project.getProjectName());
            }
        }
        return page;
    }

    @Override
    public Map<String, Object> reportDetail(String id) {
        TcReport report = requireReport(id);
        accessGuard.assertReportViewable(report);

        Map<String, Object> template = templateService.detail(report.getTemplateId());
        List<TcReportPlan> links = reportPlanMapper.selectList(new LambdaQueryWrapper<TcReportPlan>()
                .eq(TcReportPlan::getReportId, report.getId()));
        List<String> planIds = new ArrayList<>();
        Map<String, TcReportPlan> linkByPlan = new LinkedHashMap<>();
        if (links != null) {
            for (TcReportPlan link : links) {
                planIds.add(link.getPlanId());
                linkByPlan.put(link.getPlanId(), link);
            }
        }

        List<TcPlan> plans = new ArrayList<>();
        Map<String, TcPlan> planMap = new LinkedHashMap<>();
        if (!planIds.isEmpty()) {
            List<TcPlan> rawPlans = planMapper.selectBatchIds(planIds);
            Map<String, TcPlan> rawMap = new HashMap<>();
            if (rawPlans != null) {
                for (TcPlan plan : rawPlans) {
                    if (plan.getDeleted() == null || plan.getDeleted() == 0) {
                        rawMap.put(plan.getId(), plan);
                    }
                }
            }
            for (String planId : planIds) {
                TcPlan plan = rawMap.get(planId);
                if (plan != null) {
                    plans.add(plan);
                    planMap.put(plan.getId(), plan);
                }
            }
        }

        List<TcPlanCase> planCases = Collections.emptyList();
        if (!planIds.isEmpty()) {
            List<TcPlanCase> rawRows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                    .in(TcPlanCase::getPlanId, planIds));
            if (rawRows != null) {
                // 已删除的计划不再参与报告统计，其执行记录一并忽略
                List<TcPlanCase> activeRows = new ArrayList<>();
                for (TcPlanCase row : rawRows) {
                    if (planMap.containsKey(row.getPlanId())) {
                        activeRows.add(row);
                    }
                }
                planCases = activeRows;
            }
        }
        Map<String, TcPlanCase> planCaseMap = new HashMap<>();
        for (TcPlanCase row : planCases) {
            planCaseMap.put(row.getId(), row);
        }

        // 关联缺陷：只取当前计划内用例执行结果关联的 BUG，并且工作项未被删除
        List<TcWorkItemLink> bugLinks = new ArrayList<>();
        if (!planCaseMap.isEmpty()) {
            List<TcWorkItemLink> rawLinks = linkMapper.selectList(new LambdaQueryWrapper<TcWorkItemLink>()
                    .eq(TcWorkItemLink::getBizType, TestConstants.BIZ_PLAN_CASE_RESULT)
                    .eq(TcWorkItemLink::getWorkItemType, TestConstants.WORK_ITEM_BUG)
                    .in(TcWorkItemLink::getBizId, planCaseMap.keySet()));
            if (rawLinks != null) {
                bugLinks = rawLinks;
            }
        }
        Map<String, Map<String, Object>> taskSummaries = linkService.summaryMap(bugLinks);
        Map<String, Map<String, Object>> defects = new LinkedHashMap<>();
        Map<String, Integer> planDefectCounts = new HashMap<>();
        Map<String, Map<Integer, Integer>> planDefectPriorityCounts = new HashMap<>();
        Map<String, Set<String>> planSeenDefects = new HashMap<>();
        for (TcWorkItemLink link : bugLinks) {
            Map<String, Object> summary = taskSummaries.get(link.getWorkItemId());
            if (summary == null) {
                // 工作项已删除或无权查看时不计入缺陷统计
                continue;
            }
            TcPlanCase planCase = planCaseMap.get(link.getBizId());
            String planId = planCase == null ? null : planCase.getPlanId();
            if (planId == null || !planMap.containsKey(planId)) {
                continue;
            }
            // 同一缺陷被同一计划内多个用例关联时，计划维度也只计 1 个
            if (planSeenDefects.computeIfAbsent(planId, k -> new HashSet<>()).add(link.getWorkItemId())) {
                planDefectCounts.merge(planId, 1, Integer::sum);
                int priority = summary.get("taskPriority") == null ? 2 : ((Number) summary.get("taskPriority")).intValue();
                planDefectPriorityCounts.computeIfAbsent(planId, k -> new HashMap<>())
                        .merge(priority, 1, Integer::sum);
            }
            if (defects.containsKey(link.getWorkItemId())) {
                continue;
            }
            Map<String, Object> defect = new LinkedHashMap<>(summary);
            TcPlan plan = planMap.get(planId);
            defect.put("planId", planId);
            defect.put("planName", plan == null ? "" : plan.getName());
            defects.put(link.getWorkItemId(), defect);
        }

        // 整体统计
        int[] totalCounts = new int[5];
        int total = 0;
        int executed = 0;
        int pass = 0;
        for (TcPlanCase row : planCases) {
            total++;
            int index = resultIndex(row.getResult());
            totalCounts[index]++;
            if (index < 4) {
                executed++;
            }
            if (index == 0) {
                pass++;
            }
        }

        // 每个计划一行
        List<Map<String, Object>> planRows = new ArrayList<>();
        int totalDefects = defects.size();
        for (TcPlan plan : plans) {
            int[] counts = new int[5];
            int planTotal = 0;
            int planExecuted = 0;
            int planPass = 0;
            for (TcPlanCase row : planCases) {
                if (!plan.getId().equals(row.getPlanId())) {
                    continue;
                }
                planTotal++;
                int index = resultIndex(row.getResult());
                counts[index]++;
                if (index < 4) {
                    planExecuted++;
                }
                if (index == 0) {
                    planPass++;
                }
            }
            BigDecimal rate = rate(planPass, planExecuted);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("planId", plan.getId());
            row.put("planName", plan.getName());
            row.put("status", plan.getStatus());
            row.put("stage", plan.getStage());
            row.put("ownerNames", plan.getOwnerNames() == null ? plan.getOwnerName() : plan.getOwnerNames());
            row.put("caseTotal", planTotal);
            row.put("caseExecuted", planExecuted);
            row.put("passRate", rate);
            row.put("distribution", distributionList(counts));
            row.put("defectCount", planDefectCounts.getOrDefault(plan.getId(), 0));
            row.put("defectPriorityDistribution",
                    priorityList(planDefectPriorityCounts.getOrDefault(plan.getId(), Collections.emptyMap())));
            planRows.add(row);
        }

        // 模块分布
        Map<String, Integer> moduleCounts = new LinkedHashMap<>();
        for (TcPlanCase row : planCases) {
            String name = row.getModuleName() == null || row.getModuleName().isBlank()
                    ? "未分类" : row.getModuleName();
            moduleCounts.merge(name, 1, Integer::sum);
        }
        List<Map<String, Object>> moduleDistribution = new ArrayList<>();
        moduleCounts.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .forEach(e -> moduleDistribution.add(namedValue(e.getKey(), e.getValue())));

        // 缺陷优先级分布（0..4 五级固定）
        Map<Integer, Integer> defectPriorityCounts = new HashMap<>();
        for (Map<String, Object> defect : defects.values()) {
            int priority = defect.get("taskPriority") == null ? 2 : ((Number) defect.get("taskPriority")).intValue();
            defectPriorityCounts.merge(priority, 1, Integer::sum);
        }

        String projectName = null;
        if (report.getProjectId() != null) {
            Project project = projectMapper.selectById(report.getProjectId());
            projectName = project == null ? null : project.getProjectName();
        }
        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("reportId", report.getId());
        overview.put("reportName", report.getName());
        overview.put("testerName", report.getTesterName());
        overview.put("startDate", report.getStartDate());
        overview.put("endDate", report.getEndDate());
        overview.put("projectId", report.getProjectId());
        overview.put("projectName", projectName);
        overview.put("creatorName", report.getCreatedBy());
        overview.put("createdTime", report.getCreatedTime());
        overview.put("planCount", plans.size());
        overview.put("total", total);
        overview.put("executed", executed);
        overview.put("passCount", pass);
        overview.put("passRate", rate(pass, executed));
        overview.put("defectCount", totalDefects);
        overview.put("summary", report.getSummary());

        List<String> planNames = new ArrayList<>();
        for (TcPlan plan : plans) {
            planNames.add(plan.getName());
        }
        Map<String, Object> reportInfo = new LinkedHashMap<>();
        reportInfo.put("id", report.getId());
        reportInfo.put("name", report.getName());
        reportInfo.put("projectId", report.getProjectId());
        reportInfo.put("projectName", projectName);
        reportInfo.put("templateId", report.getTemplateId());
        reportInfo.put("testerName", report.getTesterName());
        reportInfo.put("startDate", report.getStartDate());
        reportInfo.put("endDate", report.getEndDate());
        reportInfo.put("summary", report.getSummary());
        reportInfo.put("createdBy", report.getCreatedBy());
        reportInfo.put("createdTime", report.getCreatedTime());
        reportInfo.put("planIds", planIds);
        reportInfo.put("planNames", planNames);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("report", reportInfo);
        result.put("template", template);
        result.put("overview", overview);
        result.put("plans", planRows);
        result.put("distribution", distributionList(totalCounts));
        result.put("moduleDistribution", moduleDistribution);
        result.put("defectPriorityDistribution", priorityList(defectPriorityCounts));
        result.put("defects", new ArrayList<>(defects.values()));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String saveReport(TestReportSaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("测试报告信息不能为空");
        }
        String name = dto.getName() == null ? "" : dto.getName().trim();
        if (name.isEmpty()) {
            throw new ServiceException("测试报告名称不能为空");
        }
        if (name.length() > 200) {
            throw new ServiceException("测试报告名称不能超过 200 个字符");
        }
        List<String> planIds = distinctIds(dto.getPlanIds());
        if (planIds.isEmpty()) {
            throw new ServiceException("请选择要关联的测试计划");
        }
        List<TcPlan> plans = planMapper.selectBatchIds(planIds);
        Map<String, TcPlan> planMap = new HashMap<>();
        if (plans != null) {
            for (TcPlan plan : plans) {
                if (plan.getDeleted() == null || plan.getDeleted() == 0) {
                    planMap.put(plan.getId(), plan);
                }
            }
        }
        List<TcPlan> orderedPlans = new ArrayList<>();
        for (String planId : planIds) {
            TcPlan plan = planMap.get(planId);
            if (plan == null) {
                throw new ServiceException("所选测试计划不存在或已删除");
            }
            accessGuard.assertPlanViewable(plan);
            orderedPlans.add(plan);
        }
        String templateId = dto.getTemplateId() == null || dto.getTemplateId().isBlank()
                ? TestConstants.DEFAULT_TEMPLATE_ID : dto.getTemplateId().trim();
        Map<String, Object> template = templateService.detail(templateId);
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcReport report;
        if (creating) {
            report = new TcReport();
            report.setDeleted(0);
            report.setCreatedBy(accessGuard.currentUsername());
            report.setCreatedTime(new Date());
        } else {
            report = requireReport(dto.getId());
            accessGuard.assertReportEditable(report);
        }
        String projectId = dto.getProjectId() == null || dto.getProjectId().isBlank()
                ? orderedPlans.get(0).getProjectId() : dto.getProjectId().trim();
        report.setProjectId(projectId);
        report.setName(name);
        report.setTemplateId(templateId);
        report.setTesterName(dto.getTesterName() == null || dto.getTesterName().isBlank()
                ? accessGuard.displayName() : dto.getTesterName().trim());
        report.setStartDate(dto.getStartDate() == null || dto.getStartDate().isBlank()
                ? earliest(orderedPlans, true) : parseDate(dto.getStartDate()));
        report.setEndDate(dto.getEndDate() == null || dto.getEndDate().isBlank()
                ? earliest(orderedPlans, false) : parseDate(dto.getEndDate()));
        report.setSummary(dto.getSummary());
        report.setUpdatedBy(accessGuard.currentUsername());
        report.setUpdatedTime(new Date());
        if (creating) {
            reportMapper.insert(report);
        } else {
            reportMapper.updateById(report);
            reportPlanMapper.delete(new LambdaQueryWrapper<TcReportPlan>()
                    .eq(TcReportPlan::getReportId, report.getId()));
        }
        for (TcPlan plan : orderedPlans) {
            TcReportPlan link = new TcReportPlan();
            link.setReportId(report.getId());
            link.setPlanId(plan.getId());
            link.setPlanName(plan.getName());
            reportPlanMapper.insert(link);
        }
        return report.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSummary(String id, String summary) {
        TcReport report = requireReport(id);
        accessGuard.assertReportEditable(report);
        if (summary != null && summary.length() > 20000) {
            throw new ServiceException("总结内容不能超过 20000 个字符");
        }
        report.setSummary(summary);
        report.setUpdatedBy(accessGuard.currentUsername());
        report.setUpdatedTime(new Date());
        reportMapper.updateById(report);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rename(String id, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new ServiceException("报告名称不能为空");
        }
        if (trimmed.length() > 200) {
            throw new ServiceException("报告名称不能超过 200 个字符");
        }
        TcReport report = requireReport(id);
        accessGuard.assertReportEditable(report);
        report.setName(trimmed);
        report.setUpdatedBy(accessGuard.currentUsername());
        report.setUpdatedTime(new Date());
        reportMapper.updateById(report);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReport(String id) {
        TcReport report = requireReport(id);
        if (!accessGuard.isAdmin() && !accessGuard.currentUsername().equals(report.getCreatedBy())) {
            throw new ServiceException("只有管理员或报告创建人可以删除报告");
        }
        report.setDeleted(1);
        report.setUpdatedBy(accessGuard.currentUsername());
        report.setUpdatedTime(new Date());
        reportMapper.updateById(report);
    }

    // ==================================================================

    private TcReport requireReport(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("测试报告 ID 不能为空");
        }
        TcReport report = reportMapper.selectById(id);
        if (report == null || report.getDeleted() != null && report.getDeleted() == 1) {
            throw new ServiceException("测试报告不存在或已删除");
        }
        return report;
    }

    private int resultIndex(String result) {
        if (result == null) {
            return 4;
        }
        switch (result) {
            case TestConstants.RESULT_PASS:
                return 0;
            case TestConstants.RESULT_FAIL:
                return 1;
            case TestConstants.RESULT_BLOCKED:
                return 2;
            case TestConstants.RESULT_SKIPPED:
                return 3;
            default:
                return 4;
        }
    }

    private List<Map<String, Object>> distributionList(int[] counts) {
        String[] names = {"通过", "失败", "阻塞", "跳过", "未执行"};
        String[] keys = {TestConstants.RESULT_PASS, TestConstants.RESULT_FAIL, TestConstants.RESULT_BLOCKED,
                TestConstants.RESULT_SKIPPED, TestConstants.RESULT_NOT_EXECUTED};
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", keys[i]);
            item.put("name", names[i]);
            item.put("value", counts[i]);
            list.add(item);
        }
        return list;
    }

    private List<Map<String, Object>> priorityList(Map<Integer, Integer> counts) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("priority", i);
            item.put("name", PRIORITY_LABELS[i]);
            item.put("value", counts.getOrDefault(i, 0));
            list.add(item);
        }
        return list;
    }

    private Map<String, Object> namedValue(String name, int value) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", name);
        item.put("value", value);
        return item;
    }

    private BigDecimal rate(int pass, int executed) {
        if (executed <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(pass * 100.0 / executed).setScale(2, RoundingMode.HALF_UP);
    }

    private Date earliest(List<TcPlan> plans, boolean start) {
        Date result = null;
        for (TcPlan plan : plans) {
            Date date = start ? plan.getStartDate() : plan.getEndDate();
            if (date == null) {
                continue;
            }
            if (result == null) {
                result = date;
            } else if (start && date.before(result)) {
                result = date;
            } else if (!start && date.after(result)) {
                result = date;
            }
        }
        return result;
    }

    private Date parseDate(String text) {
        try {
            LocalDate date = LocalDate.parse(text.trim());
            return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
        } catch (Exception e) {
            throw new ServiceException("日期格式应为 yyyy-MM-dd：" + text);
        }
    }

    private List<String> distinctIds(List<String> ids) {
        List<String> result = new ArrayList<>();
        if (ids == null) {
            return result;
        }
        for (String id : ids) {
            if (id != null && !id.isBlank() && !result.contains(id.trim())) {
                result.add(id.trim());
            }
        }
        return result;
    }
}