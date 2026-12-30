package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.dto.TestLibraryFavoriteDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestLibraryPermissionSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestLibrarySaveDTO;
import com.laigeoffer.pmhub.project.service.test.TestLibraryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用例库接口：列表、详情、维护、收藏、权限。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test/library")
public class TestLibraryController {

    private final TestLibraryService libraryService;

    @RequiresPermissions("test:case:list")
    @GetMapping("/list")
    public AjaxResult list(@RequestParam(required = false) String keyword) {
        return AjaxResult.success(libraryService.listLibraries(keyword));
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/detail/{id}")
    public AjaxResult detail(@PathVariable String id) {
        return AjaxResult.success(libraryService.libraryDetail(id));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody TestLibrarySaveDTO dto) {
        return AjaxResult.success("保存成功", libraryService.saveLibrary(dto));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/delete")
    public AjaxResult delete(@RequestParam String id) {
        libraryService.deleteLibrary(id);
        return AjaxResult.success("用例库已删除");
    }

    @RequiresPermissions("test:case:list")
    @PostMapping("/favorite")
    public AjaxResult favorite(@RequestBody TestLibraryFavoriteDTO dto) {
        libraryService.favorite(dto);
        return AjaxResult.success("已更新");
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/permission/list")
    public AjaxResult permissionList(@RequestParam String libraryId) {
        return AjaxResult.success(libraryService.permissionList(libraryId));
    }

    @RequiresPermissions("test:config:manage")
    @PostMapping("/permission/save")
    public AjaxResult permissionSave(@RequestBody TestLibraryPermissionSaveDTO dto) {
        libraryService.savePermissions(dto);
        return AjaxResult.success("权限配置已保存");
    }
}
