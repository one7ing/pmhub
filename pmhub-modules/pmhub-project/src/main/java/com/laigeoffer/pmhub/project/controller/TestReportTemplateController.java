package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.dto.TestTemplateSaveDTO;
import com.laigeoffer.pmhub.project.service.test.TestReportTemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试报告模板接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test/report-template")
public class TestReportTemplateController {

    private final TestReportTemplateService templateService;

    @RequiresPermissions("test:report:list")
    @GetMapping("/list")
    public AjaxResult list() {
        return AjaxResult.success(templateService.listTemplates());
    }

    @RequiresPermissions("test:report:list")
    @GetMapping("/detail/{id}")
    public AjaxResult detail(@PathVariable String id) {
        return AjaxResult.success(templateService.detail(id));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody TestTemplateSaveDTO dto) {
        return AjaxResult.success("保存成功", templateService.save(dto));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/copy")
    public AjaxResult copy(@RequestParam String id) {
        return AjaxResult.success("已复制", templateService.copy(id));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/delete")
    public AjaxResult delete(@RequestParam String id) {
        templateService.delete(id);
        return AjaxResult.success("已删除");
    }
}
