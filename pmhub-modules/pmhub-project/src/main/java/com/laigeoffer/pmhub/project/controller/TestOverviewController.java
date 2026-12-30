package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.service.ITestPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试管理概览接口：我负责的计划、未完成的计划、共享用例库。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test")
public class TestOverviewController {

    private final ITestPlanService planService;

    @RequiresPermissions("test:overview:view")
    @GetMapping("/overview")
    public AjaxResult overview(@RequestParam(required = false) String projectId) {
        return AjaxResult.success(planService.overview(projectId));
    }
}
