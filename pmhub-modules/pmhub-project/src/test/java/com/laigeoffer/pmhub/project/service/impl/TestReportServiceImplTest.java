package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.TcPlanCase;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.TcReportPlan;
import com.laigeoffer.pmhub.project.domain.TcWorkItemLink;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportPlanMapper;
import com.laigeoffer.pmhub.project.mapper.TcWorkItemLinkMapper;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestReportTemplateService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestReportServiceImpl} 报告实时聚合口径测试：空计划、已删计划过滤、缺陷去重与已删缺陷过滤。
 */
@ExtendWith(MockitoExtension.class)
class TestReportServiceImplTest {

    @Mock
    private TcReportMapper reportMapper;
    @Mock
    private TcReportPlanMapper reportPlanMapper;
    @Mock
    private TcPlanMapper planMapper;
    @Mock
    private TcPlanCaseMapper planCaseMapper;
    @Mock
    private TcWorkItemLinkMapper linkMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private TestReportTemplateService templateService;
    @Mock
    private TestWorkItemLinkService linkService;
    @Mock
    private TestAccessGuard accessGuard;

    @InjectMocks
    private TestReportServiceImpl service;

    @BeforeAll
    static void initMybatisTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.laigeoffer.pmhub.project.mapper.TestReportMapper");
        TableInfoHelper.initTableInfo(assistant, TcReport.class);
        TableInfoHelper.initTableInfo(assistant, TcReportPlan.class);
        TableInfoHelper.initTableInfo(assistant, TcPlan.class);
        TableInfoHelper.initTableInfo(assistant, TcPlanCase.class);
        TableInfoHelper.initTableInfo(assistant, TcWorkItemLink.class);
    }

    @Test
    void reportDetail_shouldAggregateActivePlansAndDeduplicateDefects() {
        TcReport report = report("r1");
        when(reportMapper.selectById("r1")).thenReturn(report);
        when(templateService.detail("tpl1")).thenReturn(Map.of("components", List.of("OVERVIEW")));

        TcReportPlan link1 = reportPlan("p1");
        TcReportPlan link2 = reportPlan("p2");
        when(reportPlanMapper.selectList(any())).thenReturn(List.of(link1, link2));

        TcPlan activePlan = plan("p1", "计划A", 0);
        TcPlan deletedPlan = plan("p2", "已删计划", 1);
        when(planMapper.selectBatchIds(List.of("p1", "p2"))).thenReturn(List.of(activePlan, deletedPlan));

        TcPlanCase pc1 = planCase("pc1", "p1", "PASS", "登录模块");
        TcPlanCase pc2 = planCase("pc2", "p1", "FAIL", "登录模块");
        TcPlanCase pc3 = planCase("pc3", "p2", "PASS", "遗留模块");
        when(planCaseMapper.selectList(any())).thenReturn(List.of(pc1, pc2, pc3));

        TcWorkItemLink bug1Pc1 = bugLink("pc1", "bug1");
        TcWorkItemLink bug1Pc2 = bugLink("pc2", "bug1");
        TcWorkItemLink deletedBug = bugLink("pc2", "bugDeleted");
        TcWorkItemLink bug2 = bugLink("pc2", "bug2");
        TcWorkItemLink bugInDeletedPlan = bugLink("pc3", "bug3");
        when(linkMapper.selectList(any())).thenReturn(List.of(bug1Pc1, bug1Pc2, deletedBug, bug2, bugInDeletedPlan));

        Map<String, Map<String, Object>> summaries = new LinkedHashMap<>();
        summaries.put("bug1", summary("bug1", "登录失败", 0));
        summaries.put("bug2", summary("bug2", "按钮错位", 3));
        summaries.put("bug3", summary("bug3", "已删计划里的缺陷", 1));
        when(linkService.summaryMap(any())).thenReturn(summaries);

        Map<String, Object> result = service.reportDetail("r1");

        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) result.get("overview");
        assertEquals(1, overview.get("planCount"));
        assertEquals(2, overview.get("total"));
        assertEquals(2, overview.get("executed"));
        assertEquals(1, overview.get("passCount"));
        assertEquals(new BigDecimal("50.00"), overview.get("passRate"));
        assertEquals(2, overview.get("defectCount"));

        List<Map<String, Object>> plans = (List<Map<String, Object>>) result.get("plans");
        assertEquals(1, plans.size());
        assertEquals("p1", plans.get(0).get("planId"));
        assertEquals("计划A", plans.get(0).get("planName"));
        assertEquals(2, plans.get(0).get("caseTotal"));
        assertEquals(2, plans.get(0).get("caseExecuted"));
        assertEquals(new BigDecimal("50.00"), plans.get(0).get("passRate"));
        // 同一缺陷在计划内被 2 条用例关联只计 1 个，加上 bug2 共 2 个
        assertEquals(2, plans.get(0).get("defectCount"));
        List<?> planDist = (List<?>) plans.get(0).get("distribution");
        assertEquals(1, distValue(planDist, "key", "PASS"));
        assertEquals(1, distValue(planDist, "key", "FAIL"));
        assertEquals(0, distValue(planDist, "key", "NOT_EXECUTED"));
        List<?> priorityDist = (List<?>) plans.get(0).get("defectPriorityDistribution");
        assertEquals(1, distValue(priorityDist, "priority", 0));
        assertEquals(1, distValue(priorityDist, "priority", 3));

        List<?> defects = (List<?>) result.get("defects");
        assertEquals(2, defects.size());
        List<?> modules = (List<?>) result.get("moduleDistribution");
        assertEquals(1, modules.size());
        assertEquals("登录模块", ((Map<String, Object>) modules.get(0)).get("name"));
        assertEquals(2, ((Map<String, Object>) modules.get(0)).get("value"));
    }

    @Test
    void reportDetail_emptyPlans_shouldReturnZeroStatistics() {
        when(reportMapper.selectById("r1")).thenReturn(report("r1"));
        when(templateService.detail("tpl1")).thenReturn(Map.of("components", List.of()));
        when(reportPlanMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(linkService.summaryMap(any())).thenReturn(Collections.emptyMap());

        Map<String, Object> result = service.reportDetail("r1");

        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) result.get("overview");
        assertEquals(0, overview.get("planCount"));
        assertEquals(0, overview.get("total"));
        assertEquals(0, overview.get("executed"));
        assertEquals(0, overview.get("passCount"));
        assertEquals(BigDecimal.ZERO, overview.get("passRate"));
        assertEquals(0, overview.get("defectCount"));
        assertTrue(((List<?>) result.get("plans")).isEmpty());
        assertTrue(((List<?>) result.get("defects")).isEmpty());
        verify(planMapper, never()).selectBatchIds(any());
        verify(planCaseMapper, never()).selectList(any());
    }

    @Test
    void reportDetail_onlyDeletedPlan_shouldBeIgnored() {
        when(reportMapper.selectById("r1")).thenReturn(report("r1"));
        when(templateService.detail("tpl1")).thenReturn(Map.of("components", List.of()));
        when(reportPlanMapper.selectList(any())).thenReturn(List.of(reportPlan("p2")));
        when(planMapper.selectBatchIds(List.of("p2"))).thenReturn(List.of(plan("p2", "已删计划", 1)));
        TcPlanCase pc = planCase("pc3", "p2", "PASS", "遗留模块");
        when(planCaseMapper.selectList(any())).thenReturn(List.of(pc));
        when(linkService.summaryMap(any())).thenReturn(Collections.emptyMap());

        Map<String, Object> result = service.reportDetail("r1");

        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) result.get("overview");
        // 计划已删除后，其执行记录不再计入总用例数
        assertEquals(0, overview.get("total"));
        assertEquals(0, overview.get("executed"));
        assertEquals(0, overview.get("planCount"));
        assertTrue(((List<?>) result.get("plans")).isEmpty());
    }

    @Test
    void reportDetail_deletedDefectShouldNotBeCounted() {
        when(reportMapper.selectById("r1")).thenReturn(report("r1"));
        when(templateService.detail("tpl1")).thenReturn(Map.of("components", List.of()));
        when(reportPlanMapper.selectList(any())).thenReturn(List.of(reportPlan("p1")));
        when(planMapper.selectBatchIds(List.of("p1"))).thenReturn(List.of(plan("p1", "计划A", 0)));
        when(planCaseMapper.selectList(any())).thenReturn(List.of(planCase("pc1", "p1", "FAIL", "登录模块")));
        when(linkMapper.selectList(any())).thenReturn(List.of(bugLink("pc1", "bugDeleted")));
        // summaryMap 由工作项服务过滤 deleted=1，这里模拟缺陷被删后查不到摘要
        when(linkService.summaryMap(any())).thenReturn(Collections.emptyMap());

        Map<String, Object> result = service.reportDetail("r1");

        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) result.get("overview");
        assertEquals(0, overview.get("defectCount"));
        assertTrue(((List<?>) result.get("defects")).isEmpty());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> plans = (List<Map<String, Object>>) result.get("plans");
        assertEquals(1, plans.size());
        assertEquals(0, plans.get(0).get("defectCount"));
        List<?> dist = (List<?>) plans.get(0).get("defectPriorityDistribution");
        assertEquals(5, dist.size());
    }

    private TcReport report(String id) {
        TcReport report = new TcReport();
        report.setId(id);
        report.setName("回归测试报告");
        report.setTemplateId("tpl1");
        report.setDeleted(0);
        report.setCreatedBy("admin");
        return report;
    }

    private TcReportPlan reportPlan(String planId) {
        TcReportPlan link = new TcReportPlan();
        link.setReportId("r1");
        link.setPlanId(planId);
        return link;
    }

    private TcPlan plan(String id, String name, int deleted) {
        TcPlan plan = new TcPlan();
        plan.setId(id);
        plan.setName(name);
        plan.setDeleted(deleted);
        plan.setStatus("DONE");
        plan.setStage("SYSTEM");
        plan.setOwnerNames("张三");
        return plan;
    }

    private TcPlanCase planCase(String id, String planId, String result, String moduleName) {
        TcPlanCase row = new TcPlanCase();
        row.setId(id);
        row.setPlanId(planId);
        row.setResult(result);
        row.setModuleName(moduleName);
        return row;
    }

    private TcWorkItemLink bugLink(String bizId, String workItemId) {
        TcWorkItemLink link = new TcWorkItemLink();
        link.setBizType(TestConstants.BIZ_PLAN_CASE_RESULT);
        link.setBizId(bizId);
        link.setWorkItemId(workItemId);
        link.setWorkItemType(TestConstants.WORK_ITEM_BUG);
        return link;
    }

    private int distValue(List<?> list, String field, Object expected) {
        for (Object item : list) {
            if (item instanceof Map<?, ?> map && expected.equals(map.get(field))) {
                Object value = map.get("value");
                return value instanceof Number ? ((Number) value).intValue() : 0;
            }
        }
        return -1;
    }

    private Map<String, Object> summary(String id, String name, int priority) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("workItemId", id);
        map.put("taskName", name);
        map.put("taskPriority", priority);
        map.put("workItemType", TestConstants.WORK_ITEM_BUG);
        return map;
    }
}