package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPropertyConfigDTO;
import com.laigeoffer.pmhub.project.service.test.TestPlanPropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试计划属性配置接口（收编自 ONES 配置中心）。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test/plan/property")
public class TestPlanPropertyController {

    private final TestPlanPropertyService propertyService;

    @RequiresPermissions("test:plan:list")
    @GetMapping("/config")
    public AjaxResult config() {
        return AjaxResult.success(propertyService.getConfig());
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/config")
    public AjaxResult saveConfig(@RequestBody TestPlanPropertyConfigDTO dto) {
        return AjaxResult.success("计划属性已保存", propertyService.saveConfig(dto));
    }
}
