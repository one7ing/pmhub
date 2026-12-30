package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.TcCaseStep;
import com.laigeoffer.pmhub.project.domain.TcModule;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.TcPlanCase;
import com.laigeoffer.pmhub.project.domain.TcPlanConfig;
import com.laigeoffer.pmhub.project.domain.TcPlanPermission;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.TcReportPlan;
import com.laigeoffer.pmhub.project.domain.TcWorkItemLink;
import com.laigeoffer.pmhub.project.domain.dto.TestDefectCreateDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestExecDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanAddDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskReqVO;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import com.laigeoffer.pmhub.project.mapper.TcCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcCaseStepMapper;
import com.laigeoffer.pmhub.project.mapper.TcModuleMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanConfigMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanPermissionMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportMapper;
import com.laigeoffer.pmhub.project.mapper.TcReportPlanMapper;
import com.laigeoffer.pmhub.project.service.ProjectAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestLibraryService;
import com.laigeoffer.pmhub.project.service.test.TestPlanPropertyService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestPlanServiceImpl} 执行校验矩阵、跨库加用例、提缺陷事务等核心链路测试。
 */
@ExtendWith(MockitoExtension.class)
class TestPlanServiceImplTest {

    @Mock
    private TcPlanMapper planMapper;
    @Mock
    private TcPlanCaseMapper planCaseMapper;
    @Mock
    private TcPlanConfigMapper configMapper;
    @Mock
    private TcPlanPermissionMapper planPermissionMapper;
    @Mock
    private TcCaseMapper caseMapper;
    @Mock
    private TcCaseStepMapper caseStepMapper;
    @Mock
    private TcModuleMapper moduleMapper;
    @Mock
    private TcReportMapper reportMapper;
    @Mock
    private TcReportPlanMapper reportPlanMapper;
    @Mock
    private ProjectTaskMapper projectTaskMapper;
    @Mock
    private ProjectTaskService projectTaskService;
    @Mock
    private ProjectAccessGuard projectAccessGuard;
    @Mock
    private TestAccessGuard accessGuard;
    @Mock
    private TestLibraryService libraryService;
    @Mock
    private TestWorkItemLinkService linkService;
    @Mock
    private TestPlanPropertyService planPropertyService;

    @InjectMocks
    private TestPlanServiceImpl service;

    @BeforeAll
    static void initMybatisTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.laigeoffer.pmhub.project.mapper.TestPlanMapper");
        TableInfoHelper.initTableInfo(assistant, TcPlan.class);
        TableInfoHelper.initTableInfo(assistant, TcPlanCase.class);
        TableInfoHelper.initTableInfo(assistant, TcPlanConfig.class);
        TableInfoHelper.initTableInfo(assistant, TcPlanPermission.class);
        TableInfoHelper.initTableInfo(assistant, TcCase.class);
        TableInfoHelper.initTableInfo(assistant, TcCaseStep.class);
        TableInfoHelper.initTableInfo(assistant, TcModule.class);
        TableInfoHelper.initTableInfo(assistant, TcReport.class);
        TableInfoHelper.initTableInfo(assistant, TcReportPlan.class);
        TableInfoHelper.initTableInfo(assistant, TcWorkItemLink.class);
    }

    @Test
    void execute_missingPlanCaseId_shouldThrow() {
        TestExecDTO dto = new TestExecDTO();
        dto.setResult("PASS");
        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));
        assertEquals("计划用例 ID 不能为空", ex.getMessage());
    }

    @Test
    void execute_invalidResult_shouldThrow() {
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("DONE");
        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));
        assertEquals("执行结果必须是 通过/失败/阻塞/跳过 之一", ex.getMessage());
    }

    @Test
    void execute_failWithoutRemark_shouldBeBlockedByDefaultMatrix() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        when(configMapper.selectOne(any())).thenReturn(null);
        when(linkService.listLinks(TestConstants.BIZ_PLAN_CASE_RESULT, "pc1")).thenReturn(Collections.emptyList());
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("FAIL");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));

        assertEquals("请填写执行结果备注", ex.getMessage());
        verify(planCaseMapper, never()).update(isNull(), any());
    }

    @Test
    void execute_stepActualRequired_shouldBeBlockedWhenStepActualBlank() {
        TcPlanCase row = planCase("pc1", "p1", "[{\"stepNo\":1,\"action\":\"输入账号\",\"expected\":\"进入首页\"}]");
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        TcPlanConfig cfg = new TcPlanConfig();
        cfg.setScope("PLAN");
        cfg.setPlanId("p1");
        cfg.setRequireJson("{\"FAIL\":{\"stepActual\":true,\"remark\":false,\"needDefect\":false}}");
        when(configMapper.selectOne(any())).thenReturn(cfg);
        when(linkService.listLinks(TestConstants.BIZ_PLAN_CASE_RESULT, "pc1")).thenReturn(Collections.emptyList());
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("FAIL");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));

        assertEquals("请填写每个步骤的实际结果", ex.getMessage());
    }

    @Test
    void execute_needDefectRequired_shouldBeBlockedWhenNoBugLinked() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        TcPlanConfig cfg = new TcPlanConfig();
        cfg.setScope("PLAN");
        cfg.setPlanId("p1");
        cfg.setRequireJson("{\"FAIL\":{\"stepActual\":false,\"remark\":false,\"needDefect\":true}}");
        when(configMapper.selectOne(any())).thenReturn(cfg);
        when(linkService.listLinks(TestConstants.BIZ_PLAN_CASE_RESULT, "pc1")).thenReturn(Collections.emptyList());
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("FAIL");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));

        assertEquals("请至少关联一个缺陷", ex.getMessage());
    }

    @Test
    void execute_invalidStepResult_shouldThrow() {
        TcPlanCase row = planCase("pc1", "p1", "[{\"stepNo\":1,\"action\":\"输入账号\",\"expected\":\"进入首页\"}]");
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        TestStepDTO step = new TestStepDTO();
        step.setStepNo(1);
        step.setActual("已输入");
        step.setResult("BAD");
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("PASS");
        dto.setSteps(List.of(step));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.execute(dto));
        assertEquals("步骤结果不合法", ex.getMessage());
    }

    @Test
    void execute_passSuccess_shouldUpdateRowAndRecountPlanStats() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", "proj1");
        TcPlanCase fresh = new TcPlanCase();
        fresh.setId("pc1");
        fresh.setPlanId("p1");
        fresh.setResult("PASS");
        TcPlanCase countedRow = new TcPlanCase();
        countedRow.setResult("PASS");
        when(planCaseMapper.selectById("pc1")).thenReturn(row, fresh);
        when(planMapper.selectById("p1")).thenReturn(plan);
        when(configMapper.selectOne(any())).thenReturn(null);
        when(linkService.listLinks(TestConstants.BIZ_PLAN_CASE_RESULT, "pc1")).thenReturn(Collections.emptyList());
        when(accessGuard.currentUserId()).thenReturn(1L);
        when(accessGuard.displayName()).thenReturn("管理员");
        when(accessGuard.currentUsername()).thenReturn("admin");
        when(planCaseMapper.selectList(any())).thenReturn(List.of(countedRow));
        when(planMapper.updateById(plan)).thenReturn(1);
        TestExecDTO dto = new TestExecDTO();
        dto.setPlanCaseId("pc1");
        dto.setResult("PASS");

        Map<String, Object> result = service.execute(dto);

        assertNotNull(result.get("planCase"));
        @SuppressWarnings("unchecked")
        Map<String, Object> stats = (Map<String, Object>) result.get("planStats");
        assertEquals(1, stats.get("caseTotal"));
        assertEquals(1, stats.get("caseExecuted"));
        assertEquals(new BigDecimal("100.00"), stats.get("passRate"));
        assertEquals("DONE", stats.get("status"));
        verify(planCaseMapper).update(isNull(), any());
        verify(planMapper).updateById(plan);
    }

    @Test
    void addCases_duplicateAndDeletedSkipped_shouldAddCrossLibraryCaseWithModuleName() {
        TcPlan plan = plan("p1", "proj1");
        when(planMapper.selectById("p1")).thenReturn(plan);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcPlanCase existingRow = new TcPlanCase();
        existingRow.setCaseId("c1");
        when(planCaseMapper.selectList(any())).thenReturn(List.of(existingRow), Collections.emptyList());

        TcCase c1 = tcCase("c1", "lib1", "TC-001", "已有用例");
        TcCase c2 = new TcCase();
        c2.setId("c2");
        c2.setLibraryId("lib1");
        c2.setDeleted(1);
        c2.setCaseNo("TC-002");
        c2.setTitle("已删用例");
        TcCase c3 = tcCase("c3", "libB", "TC-003", "跨库用例");
        c3.setModuleId("mB");
        c3.setMaintainerId(9L);
        c3.setMaintainerName("测试员");
        when(caseMapper.selectBatchIds(List.of("c1", "c2", "c3"))).thenReturn(List.of(c1, c2, c3));
        TcModule moduleB = new TcModule();
        moduleB.setId("mB");
        moduleB.setLibraryId("libB");
        moduleB.setName("B模块");
        when(moduleMapper.selectList(any())).thenReturn(List.of(moduleB));
        when(caseStepMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(planCaseMapper.insert(any(TcPlanCase.class))).thenReturn(1);
        when(planMapper.updateById(plan)).thenReturn(1);
        TestPlanAddDTO dto = new TestPlanAddDTO();
        dto.setPlanId("p1");
        dto.setCaseIds(List.of("c1", "c2", "c3", "c1"));

        Map<String, Object> result = service.addCases(dto);

        assertEquals(1, result.get("added"));
        assertEquals(2, result.get("skipped"));
        ArgumentCaptor<TcPlanCase> captor = ArgumentCaptor.forClass(TcPlanCase.class);
        verify(planCaseMapper).insert(captor.capture());
        TcPlanCase saved = captor.getValue();
        assertEquals("c3", saved.getCaseId());
        assertEquals("TC-003", saved.getCaseNo());
        assertEquals("跨库用例", saved.getCaseTitle());
        assertEquals("B模块", saved.getModuleName());
        assertEquals("NOT_EXECUTED", saved.getResult());
        assertEquals(9L, saved.getExecutorId());
        assertEquals(1, saved.getSortNo());
    }

    @Test
    void addCases_emptyIds_shouldThrow() {
        TcPlan plan = plan("p1", "proj1");
        when(planMapper.selectById("p1")).thenReturn(plan);
        TestPlanAddDTO dto = new TestPlanAddDTO();
        dto.setPlanId("p1");
        dto.setCaseIds(Collections.emptyList());
        ServiceException ex = assertThrows(ServiceException.class, () -> service.addCases(dto));
        assertEquals("请选择要关联的用例", ex.getMessage());
    }

    @Test
    void createDefect_taskMissingAfterCreate_shouldThrowAndNotLink() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        Project project = new Project();
        project.setId("proj1");
        when(projectAccessGuard.requireProject("proj1")).thenReturn(project);
        when(projectTaskService.add(any(TaskReqVO.class))).thenReturn("task1");
        when(projectTaskMapper.selectById("task1")).thenReturn(null);
        TestDefectCreateDTO dto = new TestDefectCreateDTO();
        dto.setPlanCaseId("pc1");
        dto.setTitle("登录按钮无响应");
        dto.setPriority(2);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.createDefect(dto));

        assertEquals("创建缺陷失败，请稍后重试", ex.getMessage());
        verify(linkService, never()).linkTask(anyString(), anyString(), any(ProjectTask.class));
    }

    @Test
    void createDefect_success_shouldCreateBugAndLinkToResult() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", "proj1");
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        Project project = new Project();
        project.setId("proj1");
        when(projectAccessGuard.requireProject("proj1")).thenReturn(project);
        when(projectTaskService.add(any(TaskReqVO.class))).thenReturn("task1");
        ProjectTask task = new ProjectTask();
        task.setId("task1");
        task.setTaskName("登录按钮无响应");
        task.setWorkItemType("BUG");
        when(projectTaskMapper.selectById("task1")).thenReturn(task);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("workItemId", "task1");
        when(linkService.toSummary(task)).thenReturn(summary);
        TestDefectCreateDTO dto = new TestDefectCreateDTO();
        dto.setPlanCaseId("pc1");
        dto.setTitle(" 登录按钮无响应 ");
        dto.setPriority(1);
        dto.setDescription("点击无响应");

        Map<String, Object> result = service.createDefect(dto);

        assertEquals("task1", result.get("workItemId"));
        ArgumentCaptor<TaskReqVO> reqCaptor = ArgumentCaptor.forClass(TaskReqVO.class);
        verify(projectTaskService).add(reqCaptor.capture());
        assertEquals("proj1", reqCaptor.getValue().getProjectId());
        assertEquals("登录按钮无响应", reqCaptor.getValue().getTaskName());
        assertEquals(TestConstants.WORK_ITEM_BUG, reqCaptor.getValue().getWorkItemType());
        assertEquals(1, reqCaptor.getValue().getTaskPriority());
        assertEquals(0, reqCaptor.getValue().getStatus());
        verify(linkService).linkTask(TestConstants.BIZ_PLAN_CASE_RESULT, "pc1", task);
    }

    @Test
    void createDefect_validationAndTransactionAttributes_shouldAlign() throws Exception {
        ServiceException ex1 = assertThrows(ServiceException.class, () -> service.createDefect(null));
        assertEquals("计划用例 ID 不能为空", ex1.getMessage());
        TestDefectCreateDTO dto = new TestDefectCreateDTO();
        dto.setPlanCaseId("pc1");
        dto.setTitle("bug");
        dto.setPriority(5);
        ServiceException ex2 = assertThrows(ServiceException.class, () -> service.createDefect(dto));
        assertEquals("缺陷优先级必须是 0-4 的数字", ex2.getMessage());

        Method method = TestPlanServiceImpl.class.getMethod("createDefect", TestDefectCreateDTO.class);
        Transactional tx = method.getAnnotation(Transactional.class);
        assertNotNull(tx);
        assertTrue(List.of(tx.rollbackFor()).contains(Exception.class));
    }

    @Test
    void createDefect_planWithoutProject_shouldThrowBeforeCreatingTask() {
        TcPlanCase row = planCase("pc1", "p1", null);
        TcPlan plan = plan("p1", null);
        when(planCaseMapper.selectById("pc1")).thenReturn(row);
        when(planMapper.selectById("p1")).thenReturn(plan);
        TestDefectCreateDTO dto = new TestDefectCreateDTO();
        dto.setPlanCaseId("pc1");
        dto.setTitle("bug");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.createDefect(dto));
        assertEquals("测试计划未关联项目，无法提缺陷", ex.getMessage());
        verify(projectTaskService, never()).add(any());
    }

    private TcPlan plan(String id, String projectId) {
        TcPlan plan = new TcPlan();
        plan.setId(id);
        plan.setProjectId(projectId);
        plan.setName("登录回归");
        plan.setDeleted(0);
        return plan;
    }

    private TcPlanCase planCase(String id, String planId, String stepsJson) {
        TcPlanCase row = new TcPlanCase();
        row.setId(id);
        row.setPlanId(planId);
        row.setStepsJson(stepsJson);
        row.setResult(TestConstants.RESULT_NOT_EXECUTED);
        return row;
    }

    private TcCase tcCase(String id, String libraryId, String caseNo, String title) {
        TcCase c = new TcCase();
        c.setId(id);
        c.setLibraryId(libraryId);
        c.setCaseNo(caseNo);
        c.setTitle(title);
        c.setPriority("P2");
        c.setCaseType("FUNC");
        c.setDeleted(0);
        return c;
    }
}