package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.async.AsyncTaskService;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.dto.TestDefectCreateDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestExecDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanAddDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanConfigDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanExportDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPermissionSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanStatusDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestWorkItemAddDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestWorkItemRemoveDTO;
import com.laigeoffer.pmhub.project.service.ITestPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试计划与用例执行接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test/plan")
public class TestPlanController {

    private final ITestPlanService planService;
    private final AsyncTaskService asyncTaskService;

    @RequiresPermissions("test:plan:list")
    @GetMapping("/page")
    public AjaxResult page(@RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize,
                           @RequestParam(required = false) String projectId,
                           @RequestParam(required = false) String status,
                           @RequestParam(required = false) String keyword,
                           @RequestParam(required = false) String sort) {
        PageInfo<TcPlan> page = planService.pagePlans(pageNum, pageSize, projectId, status, keyword, sort);
        return AjaxResult.success().put("rows", page.getList()).put("total", page.getTotal());
    }

    @RequiresPermissions("test:plan:list")
    @GetMapping("/detail/{planId}")
    public AjaxResult detail(@PathVariable String planId) {
        return AjaxResult.success(planService.planDetail(planId));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody TestPlanSaveDTO dto) {
        return AjaxResult.success("保存成功", planService.savePlan(dto));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/status")
    public AjaxResult status(@RequestBody TestPlanStatusDTO dto) {
        planService.updateStatus(dto);
        return AjaxResult.success("状态已更新");
    }

    @RequiresPermissions("test:plan:delete")
    @PostMapping("/delete")
    public AjaxResult delete(@RequestParam String planId) {
        planService.deletePlan(planId);
        return AjaxResult.success("测试计划已删除");
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/addCases")
    public AjaxResult addCases(@RequestBody TestPlanAddDTO dto) {
        return AjaxResult.success("添加完成", planService.addCases(dto));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/removeCase")
    public AjaxResult removeCase(@RequestParam String planCaseId) {
        planService.removeCase(planCaseId);
        return AjaxResult.success("已移除");
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/case/batch")
    public AjaxResult batchCases(@RequestBody TestPlanCaseBatchDTO dto) {
        return AjaxResult.success("批量操作已完成", planService.batchCases(dto));
    }

    @RequiresPermissions("test:plan:list")
    @GetMapping("/case/detail/{planCaseId}")
    public AjaxResult caseDetail(@PathVariable String planCaseId) {
        return AjaxResult.success(planService.caseDetail(planCaseId));
    }

    @RequiresPermissions("test:plan:execute")
    @PostMapping("/execute")
    public AjaxResult execute(@RequestBody TestExecDTO dto) {
        return AjaxResult.success("执行结果已保存", planService.execute(dto));
    }

    @RequiresPermissions("test:plan:execute")
    @PostMapping("/executeAll")
    public AjaxResult executeAll(@RequestParam String planId) {
        return AjaxResult.success("已全部标记为通过", planService.executeAll(planId));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/case/workItem/add")
    public AjaxResult addWorkItems(@RequestBody TestWorkItemAddDTO dto) {
        return AjaxResult.success("关联成功", planService.addResultWorkItems(dto));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/case/workItem/remove")
    public AjaxResult removeWorkItem(@RequestBody TestWorkItemRemoveDTO dto) {
        if (dto == null) {
            throw new ServiceException("关联记录不能为空");
        }
        planService.removeWorkItemLink(dto.getLinkId());
        return AjaxResult.success("已解除关联");
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/case/defect")
    public AjaxResult createDefect(@RequestBody TestDefectCreateDTO dto) {
        return AjaxResult.success("缺陷已创建并关联", planService.createDefect(dto));
    }

    @RequiresPermissions("test:plan:list")
    @GetMapping("/config")
    public AjaxResult getConfig(@RequestParam String planId) {
        return AjaxResult.success(planService.getConfig(planId));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/config")
    public AjaxResult saveConfig(@RequestBody TestPlanConfigDTO dto) {
        planService.saveConfig(dto);
        return AjaxResult.success("执行配置已保存");
    }

    @RequiresPermissions("test:plan:list")
    @GetMapping("/permission/list")
    public AjaxResult permissionList(@RequestParam String planId) {
        return AjaxResult.success(planService.permissionList(planId));
    }

    @RequiresPermissions("test:plan:edit")
    @PostMapping("/permission/save")
    public AjaxResult savePermissions(@RequestBody TestPlanPermissionSaveDTO dto) {
        planService.savePermissions(dto);
        return AjaxResult.success("权限配置已保存");
    }

    @RequiresPermissions("test:plan:list")
    @GetMapping("/reports")
    public AjaxResult reports(@RequestParam String planId) {
        return AjaxResult.success(planService.planReports(planId));
    }

    @RequiresPermissions("test:report:export")
    @PostMapping("/exportCases")
    public AjaxResult exportCases(@RequestBody TestPlanExportDTO dto) {
        if (dto == null || dto.getPlanId() == null || dto.getPlanId().isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                asyncTaskService.submitPlanCasesExport(dto.getPlanId(), dto.getPlanCaseIds()));
    }
}
