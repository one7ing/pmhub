package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.dto.TestPropertyConfigSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPropertySaveDTO;
import com.laigeoffer.pmhub.project.service.test.TestCasePropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用例属性与属性配置接口（收编自配置中心）。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test")
public class TestCasePropertyController {

    private final TestCasePropertyService propertyService;

    @RequiresPermissions("test:case:list")
    @GetMapping("/property/list")
    public AjaxResult listProperties() {
        return AjaxResult.success(propertyService.listProperties());
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/property/save")
    public AjaxResult saveProperty(@RequestBody TestPropertySaveDTO dto) {
        return AjaxResult.success("保存成功", propertyService.saveProperty(dto));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/property/delete")
    public AjaxResult deleteProperty(@RequestParam String id) {
        propertyService.deleteProperty(id);
        return AjaxResult.success("已删除");
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/property-config/list")
    public AjaxResult listConfigs() {
        return AjaxResult.success(propertyService.listConfigs());
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/property-config/detail/{id}")
    public AjaxResult configDetail(@PathVariable String id) {
        return AjaxResult.success(propertyService.configDetail(id));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/property-config/save")
    public AjaxResult saveConfig(@RequestBody TestPropertyConfigSaveDTO dto) {
        return AjaxResult.success("保存成功", propertyService.saveConfig(dto));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/property-config/copy")
    public AjaxResult copyConfig(@RequestParam String id) {
        return AjaxResult.success("已复制", propertyService.copyConfig(id));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/property-config/delete")
    public AjaxResult deleteConfig(@RequestParam String id) {
        propertyService.deleteConfig(id);
        return AjaxResult.success("已删除");
    }
}
