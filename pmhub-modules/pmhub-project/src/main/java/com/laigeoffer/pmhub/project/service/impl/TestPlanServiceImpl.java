package com.laigeoffer.pmhub.project.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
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
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.domain.dto.TestDefectCreateDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestExecDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanAddDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanConfigDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPermissionSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanStatusDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestSubjectDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestWorkItemAddDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskReqVO;
import com.laigeoffer.pmhub.project.domain.vo.test.PlanCaseExportVO;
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
import com.laigeoffer.pmhub.project.service.ITestPlanService;
import com.laigeoffer.pmhub.project.service.ProjectAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestLibraryService;
import com.laigeoffer.pmhub.project.service.test.TestPlanPropertyService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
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
 * 测试计划与用例执行实现。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TestPlanServiceImpl implements ITestPlanService {

    private static final SimpleDateFormat DATE_TIME_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_PLAN_NAME_LENGTH = 200;
    private static final int MAX_REMARK_LENGTH = 2000;

    private final TcPlanMapper planMapper;
    private final TcPlanCaseMapper planCaseMapper;
    private final TcPlanConfigMapper configMapper;
    private final TcPlanPermissionMapper planPermissionMapper;
    private final TcCaseMapper caseMapper;
    private final TcCaseStepMapper caseStepMapper;
    private final TcModuleMapper moduleMapper;
    private final TcReportMapper reportMapper;
    private final TcReportPlanMapper reportPlanMapper;
    private final ProjectTaskMapper projectTaskMapper;
    private final ProjectTaskService projectTaskService;
    private final ProjectAccessGuard projectAccessGuard;
    private final TestAccessGuard accessGuard;
    private final TestLibraryService libraryService;
    private final TestWorkItemLinkService linkService;
    private final TestPlanPropertyService planPropertyService;

    // ==================================================================
    // 概览与计划
    // ==================================================================

    @Override
    public Map<String, Object> overview(String projectId) {
        Long userId = accessGuard.currentUserId();
        List<TcPlan> myPlans = planMapper.selectList(new LambdaQueryWrapper<TcPlan>()
                .eq(TcPlan::getDeleted, 0)
                .and(w -> w.eq(TcPlan::getOwnerId, userId)
                        .or().like(TcPlan::getOwnerIds, "\"" + userId + "\""))
                .orderByDesc(TcPlan::getUpdatedTime)
                .last("limit 20"));
        LambdaQueryWrapper<TcPlan> openQw = new LambdaQueryWrapper<TcPlan>()
                .eq(TcPlan::getDeleted, 0)
                .ne(TcPlan::getStatus, "DONE");
        if (projectId != null && !projectId.isBlank()) {
            openQw.eq(TcPlan::getProjectId, projectId.trim());
        }
        openQw.orderByDesc(TcPlan::getUpdatedTime).last("limit 20");
        List<TcPlan> openPlans = planMapper.selectList(openQw);
        fillDistribution(myPlans);
        fillDistribution(openPlans);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("myPlans", myPlans == null ? Collections.emptyList() : myPlans);
        result.put("openPlans", openPlans == null ? Collections.emptyList() : openPlans);
        result.put("libraries", libraryService.listLibraries(null));
        return result;
    }

    @Override
    public PageInfo<TcPlan> pagePlans(int pageNum, int pageSize, String projectId, String status, String keyword, String sort) {
        int safePageNum = Math.max(1, pageNum);
        int safePageSize = Math.min(200, Math.max(1, pageSize));
        LambdaQueryWrapper<TcPlan> qw = new LambdaQueryWrapper<TcPlan>().eq(TcPlan::getDeleted, 0);
        if (projectId != null && !projectId.isBlank()) {
            qw.eq(TcPlan::getProjectId, projectId.trim());
        }
        if (status != null && !status.isBlank()) {
            qw.eq(TcPlan::getStatus, status.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.like(TcPlan::getName, keyword.trim());
        }
        if ("status".equalsIgnoreCase(sort)) {
            qw.orderByAsc(TcPlan::getStatus).orderByDesc(TcPlan::getUpdatedTime);
        } else if ("passRate".equalsIgnoreCase(sort)) {
            qw.orderByDesc(TcPlan::getPassRate);
        } else {
            qw.orderByDesc(TcPlan::getUpdatedTime);
        }
        PageHelper.startPage(safePageNum, safePageSize);
        List<TcPlan> list = planMapper.selectList(qw);
        PageInfo<TcPlan> page = new PageInfo<>(list);
        fillDistribution(page.getList());
        return page;
    }

    @Override
    public Map<String, Object> planDetail(String planId) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanViewable(plan);

        List<TcPlanCase> cases = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .eq(TcPlanCase::getPlanId, planId)
                .orderByAsc(TcPlanCase::getSortNo)
                .orderByAsc(TcPlanCase::getCreatedTime));
        if (cases == null) {
            cases = Collections.emptyList();
        }
        for (TcPlanCase row : cases) {
            row.setSteps(parseSteps(row.getStepsJson()));
        }
        Map<String, Object> planInfo = new LinkedHashMap<>();
        planInfo.put("id", plan.getId());
        planInfo.put("projectId", plan.getProjectId());
        planInfo.put("name", plan.getName());
        planInfo.put("ownerId", plan.getOwnerId());
        planInfo.put("ownerName", plan.getOwnerName());
        planInfo.put("ownerIds", parseOwnerIds(plan.getOwnerIds()));
        planInfo.put("ownerNames", plan.getOwnerNames());
        planInfo.put("stage", plan.getStage());
        planInfo.put("startDate", plan.getStartDate());
        planInfo.put("endDate", plan.getEndDate());
        planInfo.put("status", plan.getStatus());
        planInfo.put("caseTotal", plan.getCaseTotal());
        planInfo.put("caseExecuted", plan.getCaseExecuted());
        planInfo.put("passRate", plan.getPassRate());
        planInfo.put("remark", plan.getRemark());
        planInfo.put("updatedTime", plan.getUpdatedTime());

        Map<String, Object> config = getConfig(planId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("plan", planInfo);
        result.put("cases", cases);
        result.put("reports", planReports(planId));
        result.put("config", config);
        result.put("properties", planPropertyService.listEnabledProperties());
        result.put("propertyValues", planPropertyService.getValues(planId));
        result.put("stageOptions", planPropertyService.getStageOptions());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String savePlan(TestPlanSaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("测试计划信息不能为空");
        }
        String name = dto.getName() == null ? "" : dto.getName().trim();
        if (name.isEmpty()) {
            throw new ServiceException("测试计划名称不能为空");
        }
        if (name.length() > MAX_PLAN_NAME_LENGTH) {
            throw new ServiceException("测试计划名称不能超过 " + MAX_PLAN_NAME_LENGTH + " 个字符");
        }
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcPlan plan;
        String projectId = dto.getProjectId() == null ? null : dto.getProjectId().trim();
        if (creating) {
            if (projectId == null || projectId.isEmpty()) {
                throw new ServiceException("关联项目不能为空");
            }
            assertProjectEditable(projectId);
            plan = new TcPlan();
            plan.setProjectId(projectId);
            plan.setStatus("NOT_STARTED");
            plan.setCaseTotal(0);
            plan.setCaseExecuted(0);
            plan.setPassRate(BigDecimal.ZERO);
            plan.setDeleted(0);
            plan.setCreatedBy(accessGuard.currentUsername());
            plan.setCreatedTime(new Date());
        } else {
            plan = requirePlan(dto.getId());
            accessGuard.assertPlanEditable(plan);
            if (projectId != null && !projectId.isEmpty() && !projectId.equals(plan.getProjectId())) {
                assertProjectEditable(projectId);
                plan.setProjectId(projectId);
            }
        }
        List<Long> ownerIds = dto.getOwnerIds() == null ? new ArrayList<>() : new ArrayList<>(new LinkedHashSet<>(dto.getOwnerIds()));
        ownerIds.removeIf(id -> id == null);
        if (ownerIds.isEmpty()) {
            throw new ServiceException("测试计划负责人不能为空");
        }
        List<String> ownerNames = dto.getOwnerNames() == null ? new ArrayList<>() : new ArrayList<>(dto.getOwnerNames());
        if (ownerNames.size() < ownerIds.size()) {
            while (ownerNames.size() < ownerIds.size()) {
                ownerNames.add("成员" + ownerIds.get(ownerNames.size()));
            }
        }
        String joinedNames = String.join("、", ownerNames);
        if (joinedNames.length() > 500) {
            throw new ServiceException("负责人过多，请精简后再保存");
        }
        // 测试阶段以「计划属性」配置为准，未配置时回退内置 5 项
        String stage = planPropertyService.resolveStage(dto.getStage(), creating ? null : plan.getStage());
        if (dto.getRemark() != null && dto.getRemark().length() > 2000) {
            throw new ServiceException("备注不能超过 2000 个字符");
        }
        // 先校验自定义属性再落库，避免必填缺失时留下半条计划数据
        boolean hasPropertyValues = dto.getPropertyValues() != null;
        if (creating || hasPropertyValues) {
            planPropertyService.validateValues(dto.getPropertyValues(), creating);
        }
        plan.setName(name);
        plan.setOwnerId(ownerIds.get(0));
        plan.setOwnerName(ownerNames.get(0));
        plan.setOwnerIds(JSON.toJSONString(ownerIds));
        plan.setOwnerNames(joinedNames);
        plan.setStage(stage);
        plan.setStartDate(parseDate(dto.getStartDate()));
        plan.setEndDate(parseDate(dto.getEndDate()));
        plan.setRemark(dto.getRemark());
        plan.setUpdatedBy(accessGuard.currentUsername());
        plan.setUpdatedTime(new Date());
        if (creating) {
            planMapper.insert(plan);
        } else {
            planMapper.updateById(plan);
        }
        // 新建计划始终写入属性值（含必填校验）；编辑仅在显式提交属性时重写，未提交则保留
        if (creating || hasPropertyValues) {
            planPropertyService.saveValues(plan.getId(), dto.getPropertyValues(), creating);
        }
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(TestPlanStatusDTO dto) {
        if (dto == null || dto.getPlanId() == null || dto.getPlanId().isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        String status = dto.getStatus() == null ? "" : dto.getStatus().trim();
        if (!TestConstants.PLAN_STATUS.contains(status)) {
            throw new ServiceException("计划状态不合法");
        }
        TcPlan plan = requirePlan(dto.getPlanId());
        accessGuard.assertPlanEditable(plan);
        plan.setStatus(status);
        plan.setUpdatedBy(accessGuard.currentUsername());
        plan.setUpdatedTime(new Date());
        planMapper.updateById(plan);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(String planId) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanEditable(plan);
        plan.setDeleted(1);
        plan.setUpdatedBy(accessGuard.currentUsername());
        plan.setUpdatedTime(new Date());
        planMapper.updateById(plan);
    }

    // ==================================================================
    // 计划内用例
    // ==================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> addCases(TestPlanAddDTO dto) {
        if (dto == null || dto.getPlanId() == null || dto.getPlanId().isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        TcPlan plan = requirePlan(dto.getPlanId());
        accessGuard.assertPlanEditable(plan);
        List<String> caseIds = distinctIds(dto.getCaseIds());
        if (caseIds.isEmpty()) {
            throw new ServiceException("请选择要关联的用例");
        }
        Set<String> existing = new HashSet<>();
        List<TcPlanCase> rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .select(TcPlanCase::getCaseId)
                .eq(TcPlanCase::getPlanId, plan.getId()));
        if (rows != null) {
            for (TcPlanCase row : rows) {
                existing.add(row.getCaseId());
            }
        }
        int added = 0;
        int skipped = 0;
        int sortNo = nextSortNo(plan.getId());
        List<TcCase> cases = caseMapper.selectBatchIds(caseIds);
        Map<String, TcCase> caseMap = new HashMap<>();
        if (cases != null) {
            for (TcCase c : cases) {
                if (c.getDeleted() == null || c.getDeleted() == 0) {
                    caseMap.put(c.getId(), c);
                }
            }
        }
        Map<String, Map<String, String>> libraryModuleNames = new HashMap<>();
        for (String caseId : caseIds) {
            TcCase c = caseMap.get(caseId);
            if (c == null || !existing.add(caseId)) {
                skipped++;
                continue;
            }
            Map<String, String> moduleNames = libraryModuleNames.computeIfAbsent(c.getLibraryId(), this::moduleNameMap);
            List<TestStepDTO> steps = stepsOfCase(c.getId());
            TcPlanCase row = new TcPlanCase();
            row.setPlanId(plan.getId());
            row.setCaseId(c.getId());
            row.setCaseNo(c.getCaseNo());
            row.setCaseTitle(c.getTitle());
            row.setPriority(c.getPriority());
            row.setCaseType(c.getCaseType());
            row.setModuleName(c.getModuleId() == null ? null : moduleNames.get(c.getModuleId()));
            row.setStepsJson(JSON.toJSONString(steps));
            row.setResult(TestConstants.RESULT_NOT_EXECUTED);
            row.setExecutorId(c.getMaintainerId());
            row.setExecutorName(c.getMaintainerName());
            row.setSortNo(sortNo++);
            row.setCreatedTime(new Date());
            planCaseMapper.insert(row);
            added++;
        }
        plan.setUpdatedBy(accessGuard.currentUsername());
        plan.setUpdatedTime(new Date());
        planMapper.updateById(plan);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("added", added);
        result.put("skipped", skipped);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCase(String planCaseId) {
        TcPlanCase row = requirePlanCase(planCaseId);
        TcPlan plan = requirePlan(row.getPlanId());
        accessGuard.assertPlanEditable(plan);
        planCaseMapper.deleteById(planCaseId);
        linkService.removeAllLinks(TestConstants.BIZ_PLAN_CASE_RESULT, planCaseId);
        recount(plan.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batchCases(TestPlanCaseBatchDTO dto) {
        if (dto == null || dto.getPlanId() == null || dto.getPlanId().isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        if (dto.getAction() == null || dto.getAction().isBlank()) {
            throw new ServiceException("批量操作类型不能为空");
        }
        TcPlan plan = requirePlan(dto.getPlanId());
        accessGuard.assertPlanEditable(plan);
        List<String> ids = distinctIds(dto.getPlanCaseIds());
        if (ids.isEmpty()) {
            throw new ServiceException("请选择需要操作的用例");
        }
        List<TcPlanCase> rows = planCaseMapper.selectBatchIds(ids);
        Map<String, TcPlanCase> rowMap = new HashMap<>();
        if (rows != null) {
            for (TcPlanCase row : rows) {
                if (plan.getId().equals(row.getPlanId())) {
                    rowMap.put(row.getId(), row);
                }
            }
        }
        String action = dto.getAction().trim().toUpperCase();
        int success = 0;
        int failed = 0;
        int skipped = 0;

        switch (action) {
            case "SET_EXECUTOR": {
                if (dto.getExecutorId() == null) {
                    throw new ServiceException("请选择执行人");
                }
                for (String id : ids) {
                    TcPlanCase row = rowMap.get(id);
                    if (row == null) {
                        failed++;
                        continue;
                    }
                    row.setExecutorId(dto.getExecutorId());
                    row.setExecutorName(dto.getExecutorName() == null ? "成员" + dto.getExecutorId() : dto.getExecutorName());
                    planCaseMapper.updateById(row);
                    success++;
                }
                break;
            }
            case "SET_RESULT": {
                String result = dto.getResult() == null ? "" : dto.getResult().trim();
                boolean notExecuted = TestConstants.RESULT_NOT_EXECUTED.equals(result);
                if (!notExecuted && !TestConstants.EXEC_RESULTS.contains(result)) {
                    throw new ServiceException("执行结果不合法");
                }
                Date now = new Date();
                for (String id : ids) {
                    TcPlanCase row = rowMap.get(id);
                    if (row == null) {
                        failed++;
                        continue;
                    }
                    LambdaUpdateWrapper<TcPlanCase> uw = new LambdaUpdateWrapper<TcPlanCase>()
                            .eq(TcPlanCase::getId, row.getId())
                            .set(TcPlanCase::getResult, result)
                            .set(TcPlanCase::getExecutedAt, notExecuted ? null : now)
                            .set(TcPlanCase::getExecutedById, notExecuted ? null : accessGuard.currentUserId())
                            .set(TcPlanCase::getExecutedByName, notExecuted ? null : accessGuard.displayName());
                    planCaseMapper.update(null, uw);
                    success++;
                }
                recount(plan.getId());
                break;
            }
            case "REMOVE": {
                for (String id : ids) {
                    if (!rowMap.containsKey(id)) {
                        failed++;
                        continue;
                    }
                    planCaseMapper.deleteById(id);
                    linkService.removeAllLinks(TestConstants.BIZ_PLAN_CASE_RESULT, id);
                    success++;
                }
                recount(plan.getId());
                break;
            }
            case "LINK_PLAN": {
                if (dto.getTargetPlanId() == null || dto.getTargetPlanId().isBlank()) {
                    throw new ServiceException("请选择要关联的目标测试计划");
                }
                TcPlan target = requirePlan(dto.getTargetPlanId());
                if (target.getId().equals(plan.getId())) {
                    throw new ServiceException("目标测试计划不能是当前计划");
                }
                accessGuard.assertPlanEditable(target);
                int sortNo = nextSortNo(target.getId());
                for (String id : ids) {
                    TcPlanCase row = rowMap.get(id);
                    if (row == null) {
                        failed++;
                        continue;
                    }
                    Long exists = planCaseMapper.selectCount(new LambdaQueryWrapper<TcPlanCase>()
                            .eq(TcPlanCase::getPlanId, target.getId())
                            .eq(TcPlanCase::getCaseId, row.getCaseId()));
                    if (exists != null && exists > 0) {
                        skipped++;
                        continue;
                    }
                    TcPlanCase copy = new TcPlanCase();
                    copy.setPlanId(target.getId());
                    copy.setCaseId(row.getCaseId());
                    copy.setCaseNo(row.getCaseNo());
                    copy.setCaseTitle(row.getCaseTitle());
                    copy.setPriority(row.getPriority());
                    copy.setCaseType(row.getCaseType());
                    copy.setModuleName(row.getModuleName());
                    copy.setStepsJson(row.getStepsJson());
                    copy.setExecutorId(row.getExecutorId());
                    copy.setExecutorName(row.getExecutorName());
                    copy.setResult(TestConstants.RESULT_NOT_EXECUTED);
                    copy.setSortNo(sortNo++);
                    copy.setCreatedTime(new Date());
                    planCaseMapper.insert(copy);
                    success++;
                }
                recount(target.getId());
                break;
            }
            default:
                throw new ServiceException("不支持的批量操作");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("skipped", skipped);
        return result;
    }

    @Override
    public Map<String, Object> caseDetail(String planCaseId) {
        TcPlanCase row = requirePlanCase(planCaseId);
        TcPlan plan = requirePlan(row.getPlanId());
        accessGuard.assertPlanViewable(plan);
        row.setSteps(parseSteps(row.getStepsJson()));

        List<Map<String, Object>> caseLinks = row.getCaseId() == null
                ? Collections.emptyList() : linkService.summaries(TestConstants.BIZ_CASE, row.getCaseId());
        List<Map<String, Object>> resultLinks = linkService.summaries(TestConstants.BIZ_PLAN_CASE_RESULT, row.getId());

        List<TcPlanCase> siblings = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .select(TcPlanCase::getId)
                .eq(TcPlanCase::getPlanId, plan.getId())
                .orderByAsc(TcPlanCase::getSortNo)
                .orderByAsc(TcPlanCase::getCreatedTime));
        String prevId = null;
        String nextId = null;
        if (siblings != null) {
            for (int i = 0; i < siblings.size(); i++) {
                if (siblings.get(i).getId().equals(row.getId())) {
                    prevId = i > 0 ? siblings.get(i - 1).getId() : null;
                    nextId = i < siblings.size() - 1 ? siblings.get(i + 1).getId() : null;
                    break;
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("planCase", row);
        result.put("plan", planBrief(plan));
        result.put("caseLinks", caseLinks);
        result.put("resultLinks", resultLinks);
        result.put("config", getConfig(plan.getId()).get("matrix"));
        result.put("prevId", prevId);
        result.put("nextId", nextId);
        return result;
    }

    // ==================================================================
    // 执行
    // ==================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> execute(TestExecDTO dto) {
        if (dto == null || dto.getPlanCaseId() == null || dto.getPlanCaseId().isBlank()) {
            throw new ServiceException("计划用例 ID 不能为空");
        }
        String result = TestConstants.requireExecResult(dto.getResult() == null ? null : dto.getResult().trim());
        String resultRemark = dto.getResultRemark() == null ? null : dto.getResultRemark().trim();
        if (resultRemark != null && resultRemark.length() > MAX_REMARK_LENGTH) {
            throw new ServiceException("执行结果备注不能超过 " + MAX_REMARK_LENGTH + " 个字符");
        }
        TcPlanCase row = requirePlanCase(dto.getPlanCaseId());
        TcPlan plan = requirePlan(row.getPlanId());
        accessGuard.assertPlanEditable(plan);

        List<TestStepDTO> snapshot = parseSteps(row.getStepsJson());
        Map<Integer, TestStepDTO> inputSteps = new HashMap<>();
        if (dto.getSteps() != null) {
            int index = 1;
            for (TestStepDTO input : dto.getSteps()) {
                if (input == null) {
                    index++;
                    continue;
                }
                int no = input.getStepNo() == null ? index : input.getStepNo();
                inputSteps.put(no, input);
                index++;
            }
        }
        boolean stepActualBlank = false;
        if (!snapshot.isEmpty()) {
            for (int i = 0; i < snapshot.size(); i++) {
                TestStepDTO step = snapshot.get(i);
                int no = i + 1;
                TestStepDTO input = inputSteps.get(no);
                String actual = input == null || input.getActual() == null ? null : input.getActual().trim();
                String stepResult = input == null || input.getResult() == null ? null : input.getResult().trim();
                if (stepResult != null && stepResult.isEmpty()) {
                    stepResult = null;
                }
                if (stepResult != null && !TestConstants.EXEC_RESULTS.contains(stepResult)) {
                    throw new ServiceException("步骤结果不合法");
                }
                if (actual != null && actual.length() > 1000) {
                    throw new ServiceException("实际结果不能超过 1000 个字符");
                }
                step.setActual(actual);
                step.setResult(stepResult);
                if (actual == null || actual.isEmpty()) {
                    stepActualBlank = true;
                }
            }
        }
        long bugCount = linkService.listLinks(TestConstants.BIZ_PLAN_CASE_RESULT, row.getId()).stream()
                .filter(linkService::isBug).count();
        Map<String, Object> matrix = effectiveMatrix(plan);
        List<String> missing = TestConstants.missingRequired(matrix, result,
                resultRemark == null || resultRemark.isEmpty(), stepActualBlank, bugCount == 0);
        if (!missing.isEmpty()) {
            throw new ServiceException(String.join("；", missing));
        }

        Date now = new Date();
        String stepsJson = JSON.toJSONString(snapshot);
        planCaseMapper.update(null, new LambdaUpdateWrapper<TcPlanCase>()
                .eq(TcPlanCase::getId, row.getId())
                .set(TcPlanCase::getResult, result)
                .set(TcPlanCase::getResultRemark, resultRemark)
                .set(TcPlanCase::getStepsJson, stepsJson)
                .set(TcPlanCase::getActualResult, summarizeActual(snapshot))
                .set(TcPlanCase::getExecutedAt, now)
                .set(TcPlanCase::getExecutedById, accessGuard.currentUserId())
                .set(TcPlanCase::getExecutedByName, accessGuard.displayName()));
        TcPlan updatedPlan = recount(plan.getId());

        TcPlanCase fresh = planCaseMapper.selectById(row.getId());
        fresh.setSteps(snapshot);
        Map<String, Object> planStats = new LinkedHashMap<>();
        planStats.put("caseTotal", updatedPlan.getCaseTotal());
        planStats.put("caseExecuted", updatedPlan.getCaseExecuted());
        planStats.put("passRate", updatedPlan.getPassRate());
        planStats.put("status", updatedPlan.getStatus());
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("planCase", fresh);
        response.put("planStats", planStats);
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> executeAll(String planId) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanEditable(plan);
        List<TcPlanCase> rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .eq(TcPlanCase::getPlanId, planId)
                .eq(TcPlanCase::getResult, TestConstants.RESULT_NOT_EXECUTED));
        int count = 0;
        Date now = new Date();
        if (rows != null) {
            for (TcPlanCase row : rows) {
                planCaseMapper.update(null, new LambdaUpdateWrapper<TcPlanCase>()
                        .eq(TcPlanCase::getId, row.getId())
                        .set(TcPlanCase::getResult, TestConstants.RESULT_PASS)
                        .set(TcPlanCase::getExecutedAt, now)
                        .set(TcPlanCase::getExecutedById, accessGuard.currentUserId())
                        .set(TcPlanCase::getExecutedByName, accessGuard.displayName()));
                count++;
            }
        }
        recount(planId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", count);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> addResultWorkItems(TestWorkItemAddDTO dto) {
        if (dto == null || dto.getPlanCaseId() == null || dto.getPlanCaseId().isBlank()) {
            throw new ServiceException("计划用例 ID 不能为空");
        }
        TcPlanCase row = requirePlanCase(dto.getPlanCaseId());
        TcPlan plan = requirePlan(row.getPlanId());
        accessGuard.assertPlanEditable(plan);
        if (dto.getWorkItemIds() == null || dto.getWorkItemIds().isEmpty()) {
            throw new ServiceException("请选择要关联的工作项");
        }
        linkService.addLinks(TestConstants.BIZ_PLAN_CASE_RESULT, row.getId(), dto.getWorkItemIds(), plan.getProjectId());
        return linkService.summaries(TestConstants.BIZ_PLAN_CASE_RESULT, row.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeWorkItemLink(String linkId) {
        if (linkId == null || linkId.isBlank()) {
            throw new ServiceException("关联记录 ID 不能为空");
        }
        TcWorkItemLink link = linkMapperSelect(linkId);
        if (link == null) {
            throw new ServiceException("关联关系不存在或已解除");
        }
        if (TestConstants.BIZ_PLAN_CASE_RESULT.equals(link.getBizType())) {
            TcPlanCase row = planCaseMapper.selectById(link.getBizId());
            if (row != null) {
                TcPlan plan = requirePlan(row.getPlanId());
                accessGuard.assertPlanEditable(plan);
            }
        } else if (TestConstants.BIZ_CASE.equals(link.getBizType())) {
            TcCase c = caseMapper.selectById(link.getBizId());
            if (c != null) {
                libraryService.requireLibrary(c.getLibraryId());
                // 用例关联工作项的解除会走用例保存；这里只允许解除执行结果的关联
            }
            throw new ServiceException("请通过编辑用例维护用例关联工作项");
        }
        linkService.removeLink(linkId, link.getBizType(), link.getBizId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createDefect(TestDefectCreateDTO dto) {
        if (dto == null || dto.getPlanCaseId() == null || dto.getPlanCaseId().isBlank()) {
            throw new ServiceException("计划用例 ID 不能为空");
        }
        String title = dto.getTitle() == null ? "" : dto.getTitle().trim();
        if (title.isEmpty()) {
            throw new ServiceException("缺陷标题不能为空");
        }
        if (title.length() > 200) {
            throw new ServiceException("缺陷标题不能超过 200 个字符");
        }
        int priority = dto.getPriority() == null ? 2 : dto.getPriority();
        if (priority < 0 || priority > 4) {
            throw new ServiceException("缺陷优先级必须是 0-4 的数字");
        }
        if (dto.getDescription() != null && dto.getDescription().length() > 2000) {
            throw new ServiceException("缺陷描述不能超过 2000 个字符");
        }
        TcPlanCase row = requirePlanCase(dto.getPlanCaseId());
        TcPlan plan = requirePlan(row.getPlanId());
        accessGuard.assertPlanEditable(plan);
        if (plan.getProjectId() == null || plan.getProjectId().isBlank()) {
            throw new ServiceException("测试计划未关联项目，无法提缺陷");
        }
        Project project = projectAccessGuard.requireProject(plan.getProjectId());

        TaskReqVO req = new TaskReqVO();
        req.setProjectId(project.getId());
        req.setTaskName(title);
        req.setWorkItemType(TestConstants.WORK_ITEM_BUG);
        req.setTaskPriority(priority);
        req.setDescription(dto.getDescription());
        req.setUserId(dto.getAssignTo());
        req.setStatus(0);
        String taskId = projectTaskService.add(req);
        if (taskId == null || taskId.isBlank()) {
            throw new ServiceException("创建缺陷失败，请稍后重试");
        }
        ProjectTask task = projectTaskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("创建缺陷失败，请稍后重试");
        }
        // 统一成 BUG 类型并关联到当前执行结果（同一事务，失败整体回滚）
        linkService.linkTask(TestConstants.BIZ_PLAN_CASE_RESULT, row.getId(), task);
        return linkService.toSummary(task);
    }

    // ==================================================================
    // 执行配置与权限
    // ==================================================================

    @Override
    public Map<String, Object> getConfig(String planId) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanViewable(plan);
        TcPlanConfig planCfg = findConfig(TestConstants.CONFIG_SCOPE_PLAN, plan.getId(), null);
        TcPlanConfig projectCfg = findConfig(TestConstants.CONFIG_SCOPE_PROJECT, null, plan.getProjectId());
        Map<String, Object> matrix;
        String source;
        if (planCfg != null && planCfg.getRequireJson() != null && !planCfg.getRequireJson().isBlank()) {
            matrix = parseMatrix(planCfg.getRequireJson());
            source = TestConstants.CONFIG_SCOPE_PLAN;
        } else if (projectCfg != null && projectCfg.getRequireJson() != null && !projectCfg.getRequireJson().isBlank()) {
            matrix = parseMatrix(projectCfg.getRequireJson());
            source = TestConstants.CONFIG_SCOPE_PROJECT;
        } else {
            matrix = TestConstants.defaultMatrix();
            source = "SYSTEM";
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("matrix", matrix);
        result.put("source", source);
        result.put("projectDefault", projectCfg != null && projectCfg.getRequireJson() != null
                && !projectCfg.getRequireJson().isBlank() ? parseMatrix(projectCfg.getRequireJson()) : null);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfig(TestPlanConfigDTO dto) {
        if (dto == null || dto.getMatrix() == null) {
            throw new ServiceException("执行配置不能为空");
        }
        Map<String, Object> normalized = TestConstants.normalizeMatrix(dto.getMatrix());
        String scope = dto.getScope() == null || dto.getScope().isBlank()
                ? (dto.getPlanId() != null && !dto.getPlanId().isBlank()
                ? TestConstants.CONFIG_SCOPE_PLAN : TestConstants.CONFIG_SCOPE_PROJECT)
                : dto.getScope().trim().toUpperCase();
        if (TestConstants.CONFIG_SCOPE_PLAN.equals(scope)) {
            if (dto.getPlanId() == null || dto.getPlanId().isBlank()) {
                throw new ServiceException("测试计划 ID 不能为空");
            }
            TcPlan plan = requirePlan(dto.getPlanId());
            accessGuard.assertPlanEditable(plan);
            upsertConfig(scope, null, plan.getId(), normalized);
            if (Boolean.TRUE.equals(dto.getApplyToProjectDefault())) {
                assertProjectEditable(plan.getProjectId());
                upsertConfig(TestConstants.CONFIG_SCOPE_PROJECT, null, plan.getProjectId(), normalized);
            }
        } else if (TestConstants.CONFIG_SCOPE_PROJECT.equals(scope)) {
            String projectId = dto.getProjectId();
            if ((projectId == null || projectId.isBlank()) && dto.getPlanId() != null && !dto.getPlanId().isBlank()) {
                projectId = requirePlan(dto.getPlanId()).getProjectId();
            }
            if (projectId == null || projectId.isBlank()) {
                throw new ServiceException("项目 ID 不能为空");
            }
            assertProjectEditable(projectId);
            upsertConfig(TestConstants.CONFIG_SCOPE_PROJECT, null, projectId, normalized);
        } else {
            throw new ServiceException("执行配置范围不合法");
        }
    }

    @Override
    public List<Map<String, Object>> permissionList(String planId) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanViewable(plan);
        List<TcPlanPermission> rows = planPermissionMapper.selectList(new LambdaQueryWrapper<TcPlanPermission>()
                .eq(TcPlanPermission::getPlanId, planId)
                .orderByAsc(TcPlanPermission::getCreatedTime));
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            for (TcPlanPermission row : rows) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", row.getId());
                item.put("subjectType", row.getSubjectType());
                item.put("subjectId", row.getSubjectId());
                item.put("subjectName", row.getSubjectName());
                result.add(item);
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void savePermissions(TestPlanPermissionSaveDTO dto) {
        if (dto == null || dto.getPlanId() == null || dto.getPlanId().isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        TcPlan plan = requirePlan(dto.getPlanId());
        accessGuard.assertPlanEditable(plan);
        planPermissionMapper.delete(new LambdaQueryWrapper<TcPlanPermission>()
                .eq(TcPlanPermission::getPlanId, plan.getId()));
        if (dto.getItems() != null) {
            Set<String> added = new HashSet<>();
            for (TestSubjectDTO item : dto.getItems()) {
                if (item == null) {
                    continue;
                }
                if (!TestConstants.SUBJECT_ROLE.equals(item.getSubjectType())
                        && !TestConstants.SUBJECT_USER.equals(item.getSubjectType())) {
                    throw new ServiceException("授权对象类型不合法");
                }
                if (item.getSubjectId() == null || item.getSubjectId().isBlank()) {
                    throw new ServiceException("授权对象不能为空");
                }
                String key = item.getSubjectType() + "|" + item.getSubjectId();
                if (!added.add(key)) {
                    continue;
                }
                TcPlanPermission row = new TcPlanPermission();
                row.setPlanId(plan.getId());
                row.setSubjectType(item.getSubjectType());
                row.setSubjectId(item.getSubjectId().trim());
                row.setSubjectName(item.getSubjectName());
                row.setCreatedBy(accessGuard.currentUsername());
                row.setCreatedTime(new Date());
                planPermissionMapper.insert(row);
            }
        }
    }

    @Override
    public List<Map<String, Object>> planReports(String planId) {
        List<TcReportPlan> links = reportPlanMapper.selectList(new LambdaQueryWrapper<TcReportPlan>()
                .eq(TcReportPlan::getPlanId, planId));
        List<Map<String, Object>> result = new ArrayList<>();
        if (links == null || links.isEmpty()) {
            return result;
        }
        Set<String> reportIds = new LinkedHashSet<>();
        for (TcReportPlan link : links) {
            reportIds.add(link.getReportId());
        }
        List<TcReport> reports = reportMapper.selectBatchIds(reportIds);
        if (reports != null) {
            for (TcReport report : reports) {
                if (report.getDeleted() != null && report.getDeleted() == 1) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", report.getId());
                item.put("name", report.getName());
                result.add(item);
            }
        }
        return result;
    }

    // ==================================================================
    // 导出数据
    // ==================================================================

    @Override
    public List<PlanCaseExportVO> exportRows(String planId, List<String> planCaseIds) {
        TcPlan plan = requirePlan(planId);
        accessGuard.assertPlanViewable(plan);
        List<TcPlanCase> rows;
        if (planCaseIds != null && !planCaseIds.isEmpty()) {
            List<String> ids = distinctIds(planCaseIds);
            rows = planCaseMapper.selectBatchIds(ids);
            rows = rows == null ? new ArrayList<>() : new ArrayList<>(rows);
            rows.removeIf(r -> !planId.equals(r.getPlanId()));
            rows.sort((a, b) -> Integer.compare(a.getSortNo() == null ? 0 : a.getSortNo(),
                    b.getSortNo() == null ? 0 : b.getSortNo()));
        } else {
            rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                    .eq(TcPlanCase::getPlanId, planId)
                    .orderByAsc(TcPlanCase::getSortNo));
            if (rows == null) {
                rows = new ArrayList<>();
            }
        }
        List<PlanCaseExportVO> list = new ArrayList<>();
        for (TcPlanCase row : rows) {
            PlanCaseExportVO vo = new PlanCaseExportVO();
            vo.setCaseNo(row.getCaseNo());
            vo.setCaseTitle(row.getCaseTitle());
            vo.setPriority(row.getPriority());
            vo.setCaseType(row.getCaseType());
            vo.setResultName(resultName(row.getResult()));
            vo.setExecutorName(row.getExecutedByName() != null ? row.getExecutedByName() : row.getExecutorName());
            vo.setExecutedAt(row.getExecutedAt() == null ? "" : DATE_TIME_FMT.format(row.getExecutedAt()));
            vo.setActualResult(row.getActualResult());
            vo.setResultRemark(row.getResultRemark());
            list.add(vo);
        }
        return list;
    }

    // ==================================================================
    // 公共辅助
    // ==================================================================

    /**
     * 按计划内用例当前结果重算冗余统计列，并自动流转状态。
     */
    private TcPlan recount(String planId) {
        TcPlan plan = requirePlan(planId);
        List<TcPlanCase> rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .select(TcPlanCase::getResult)
                .eq(TcPlanCase::getPlanId, planId));
        int total = rows == null ? 0 : rows.size();
        int executed = 0;
        int pass = 0;
        if (rows != null) {
            for (TcPlanCase row : rows) {
                String result = row.getResult() == null ? TestConstants.RESULT_NOT_EXECUTED : row.getResult();
                if (!TestConstants.RESULT_NOT_EXECUTED.equals(result)) {
                    executed++;
                }
                if (TestConstants.RESULT_PASS.equals(result)) {
                    pass++;
                }
            }
        }
        BigDecimal passRate = executed == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(pass * 100.0 / executed).setScale(2, RoundingMode.HALF_UP);
        String status;
        if (total == 0 || executed == 0) {
            status = "NOT_STARTED";
        } else if (executed >= total) {
            status = "DONE";
        } else {
            status = "IN_PROGRESS";
        }
        plan.setCaseTotal(total);
        plan.setCaseExecuted(executed);
        plan.setPassRate(passRate);
        plan.setStatus(status);
        plan.setUpdatedBy(accessGuard.currentUsername());
        plan.setUpdatedTime(new Date());
        planMapper.updateById(plan);
        return plan;
    }

    private void fillDistribution(List<TcPlan> plans) {
        if (plans == null || plans.isEmpty()) {
            return;
        }
        List<String> ids = new ArrayList<>();
        for (TcPlan plan : plans) {
            ids.add(plan.getId());
            Map<String, Integer> dist = new LinkedHashMap<>();
            for (String key : TestConstants.DISTRIBUTION_KEYS) {
                dist.put(key, 0);
            }
            plan.setDistribution(dist);
        }
        List<Map<String, Object>> rows = planCaseMapper.countByPlanIds(ids);
        Map<String, TcPlan> planMap = new HashMap<>();
        for (TcPlan plan : plans) {
            planMap.put(plan.getId(), plan);
        }
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String planId = String.valueOf(row.get("planId"));
                String result = row.get("result") == null ? TestConstants.RESULT_NOT_EXECUTED : String.valueOf(row.get("result"));
                int cnt = parseIntSafe(row.get("cnt"));
                TcPlan plan = planMap.get(planId);
                if (plan != null) {
                    plan.getDistribution().put(result, plan.getDistribution().getOrDefault(result, 0) + cnt);
                }
            }
        }
    }

    private TcPlanConfig findConfig(String scope, String planId, String projectId) {
        LambdaQueryWrapper<TcPlanConfig> qw = new LambdaQueryWrapper<TcPlanConfig>()
                .eq(TcPlanConfig::getScope, scope);
        if (planId != null) {
            qw.eq(TcPlanConfig::getPlanId, planId);
        }
        if (projectId != null) {
            qw.eq(TcPlanConfig::getProjectId, projectId);
        }
        qw.last("limit 1");
        return configMapper.selectOne(qw);
    }

    private void upsertConfig(String scope, String planId, String projectId, Map<String, Object> matrix) {
        TcPlanConfig existing = findConfig(scope, planId, projectId);
        String json = JSON.toJSONString(matrix);
        if (existing == null) {
            TcPlanConfig config = new TcPlanConfig();
            config.setScope(scope);
            config.setPlanId(planId);
            config.setProjectId(projectId);
            config.setRequireJson(json);
            config.setUpdatedBy(accessGuard.currentUsername());
            config.setUpdatedTime(new Date());
            configMapper.insert(config);
        } else {
            existing.setRequireJson(json);
            existing.setUpdatedBy(accessGuard.currentUsername());
            existing.setUpdatedTime(new Date());
            configMapper.updateById(existing);
        }
    }

    private Map<String, Object> effectiveMatrix(TcPlan plan) {
        TcPlanConfig planCfg = findConfig(TestConstants.CONFIG_SCOPE_PLAN, plan.getId(), null);
        if (planCfg != null && planCfg.getRequireJson() != null && !planCfg.getRequireJson().isBlank()) {
            return parseMatrix(planCfg.getRequireJson());
        }
        TcPlanConfig projectCfg = findConfig(TestConstants.CONFIG_SCOPE_PROJECT, null, plan.getProjectId());
        if (projectCfg != null && projectCfg.getRequireJson() != null && !projectCfg.getRequireJson().isBlank()) {
            return parseMatrix(projectCfg.getRequireJson());
        }
        return TestConstants.defaultMatrix();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseMatrix(String json) {
        try {
            Map<String, Object> raw = JSON.parseObject(json);
            return TestConstants.normalizeMatrix(raw);
        } catch (Exception e) {
            return TestConstants.defaultMatrix();
        }
    }

    private List<TestStepDTO> parseSteps(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<TestStepDTO> list = JSON.parseArray(json, TestStepDTO.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Long> parseOwnerIds(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<Long> list = JSON.parseArray(json, Long.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String summarizeActual(List<TestStepDTO> steps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            String actual = steps.get(i).getActual();
            if (actual == null || actual.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(i + 1).append(". ").append(actual);
        }
        String text = sb.toString();
        return text.isEmpty() ? null : (text.length() > 2000 ? text.substring(0, 2000) : text);
    }

    private List<TestStepDTO> stepsOfCase(String caseId) {
        List<TcCaseStep> rows = caseStepMapper.selectList(new LambdaQueryWrapper<TcCaseStep>()
                .eq(TcCaseStep::getCaseId, caseId)
                .orderByAsc(TcCaseStep::getStepNo));
        List<TestStepDTO> result = new ArrayList<>();
        if (rows != null) {
            int index = 1;
            for (TcCaseStep row : rows) {
                TestStepDTO step = new TestStepDTO();
                step.setStepNo(index++);
                step.setAction(row.getAction());
                step.setExpected(row.getExpected());
                result.add(step);
            }
        }
        return result;
    }

    private Map<String, String> moduleNameMap(String libraryId) {
        List<TcModule> modules = moduleMapper.selectList(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId));
        Map<String, String> map = new HashMap<>();
        if (modules != null) {
            for (TcModule module : modules) {
                map.put(module.getId(), module.getName());
            }
        }
        return map;
    }

    private int nextSortNo(String planId) {
        List<TcPlanCase> rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .select(TcPlanCase::getSortNo)
                .eq(TcPlanCase::getPlanId, planId));
        int max = 0;
        if (rows != null) {
            for (TcPlanCase row : rows) {
                if (row.getSortNo() != null && row.getSortNo() > max) {
                    max = row.getSortNo();
                }
            }
        }
        return max + 1;
    }

    private TcWorkItemLink linkMapperSelect(String linkId) {
        // 延迟到实际需要时再取，避免为单条查询引入额外依赖字段
        return linkService.findLink(linkId);
    }

    private TcPlan requirePlan(String planId) {
        if (planId == null || planId.isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        TcPlan plan = planMapper.selectById(planId);
        if (plan == null || plan.getDeleted() != null && plan.getDeleted() == 1) {
            throw new ServiceException("测试计划不存在或已删除");
        }
        return plan;
    }

    private TcPlanCase requirePlanCase(String planCaseId) {
        if (planCaseId == null || planCaseId.isBlank()) {
            throw new ServiceException("计划用例 ID 不能为空");
        }
        TcPlanCase row = planCaseMapper.selectById(planCaseId);
        if (row == null) {
            throw new ServiceException("计划内用例不存在或已移除");
        }
        return row;
    }

    private void assertProjectEditable(String projectId) {
        if (projectId == null || projectId.isBlank()) {
            throw new ServiceException("关联项目不能为空");
        }
        if (accessGuard.isAdmin()) {
            Project project = projectAccessGuard.requireProject(projectId);
            if (project == null) {
                throw new ServiceException("关联项目不存在");
            }
            return;
        }
        Project project = projectAccessGuard.requireProject(projectId);
        ProjectScope scope = projectAccessGuard.scope();
        if (!projectAccessGuard.canEdit(project, scope)) {
            throw new ServiceException("只有项目负责人、导师和成员可以在该项目下维护测试计划");
        }
    }

    private Map<String, Object> planBrief(TcPlan plan) {
        Map<String, Object> brief = new LinkedHashMap<>();
        brief.put("id", plan.getId());
        brief.put("name", plan.getName());
        brief.put("projectId", plan.getProjectId());
        brief.put("status", plan.getStatus());
        brief.put("stage", plan.getStage());
        return brief;
    }

    private Date parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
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
        if (result.size() > TestConstants.MAX_BATCH_SIZE) {
            throw new ServiceException("一次最多操作 " + TestConstants.MAX_BATCH_SIZE + " 条用例");
        }
        return result;
    }

    private static int parseIntSafe(Object value) {
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String resultName(String result) {
        if (result == null) {
            return "未执行";
        }
        switch (result) {
            case TestConstants.RESULT_PASS:
                return "通过";
            case TestConstants.RESULT_FAIL:
                return "失败";
            case TestConstants.RESULT_BLOCKED:
                return "阻塞";
            case TestConstants.RESULT_SKIPPED:
                return "跳过";
            default:
                return "未执行";
        }
    }
}