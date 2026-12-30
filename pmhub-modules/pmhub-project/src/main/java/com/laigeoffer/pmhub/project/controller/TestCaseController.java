package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.alibaba.excel.EasyExcel;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseExportDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseIdsDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleMoveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleSaveDTO;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseImportRow;
import com.laigeoffer.pmhub.project.async.AsyncTaskService;
import com.laigeoffer.pmhub.project.service.ITestCaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * 测试用例接口：功能模块、用例、批量、回收站、导入导出。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test")
public class TestCaseController {

    private final ITestCaseService caseService;
    private final AsyncTaskService asyncTaskService;

    // ---------------------------- 模块 ----------------------------

    @RequiresPermissions("test:case:list")
    @GetMapping("/module/tree")
    public AjaxResult moduleTree(@RequestParam String libraryId) {
        return AjaxResult.success(caseService.moduleTree(libraryId));
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/module/save")
    public AjaxResult saveModule(@RequestBody TestModuleSaveDTO dto) {
        return AjaxResult.success("保存成功", caseService.saveModule(dto));
    }

    @RequiresPermissions("test:case:delete")
    @PostMapping("/module/delete")
    public AjaxResult deleteModule(@RequestParam String id) {
        caseService.deleteModule(id);
        return AjaxResult.success("已删除");
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/module/move")
    public AjaxResult moveModule(@RequestBody TestModuleMoveDTO dto) {
        caseService.moveModule(dto);
        return AjaxResult.success("已移动");
    }

    // ---------------------------- 用例 ----------------------------

    @RequiresPermissions("test:case:list")
    @GetMapping("/case/page")
    public AjaxResult pageCases(@RequestParam(defaultValue = "1") int pageNum,
                                @RequestParam(defaultValue = "20") int pageSize,
                                @RequestParam String libraryId,
                                @RequestParam(required = false) String moduleId,
                                @RequestParam(required = false, defaultValue = "false") Boolean includeSub,
                                @RequestParam(required = false) String priority,
                                @RequestParam(required = false) String caseType,
                                @RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String sort) {
        PageInfo<TcCase> page = caseService.pageCases(pageNum, pageSize, libraryId, moduleId,
                includeSub, priority, caseType, keyword, sort);
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal());
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/case/detail/{id}")
    public AjaxResult caseDetail(@PathVariable String id) {
        return AjaxResult.success(caseService.caseDetail(id));
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/case/save")
    public AjaxResult saveCase(@RequestBody TestCaseSaveDTO dto) {
        return AjaxResult.success("保存成功", caseService.saveCase(dto));
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/case/copy")
    public AjaxResult copyCase(@RequestParam String id) {
        return AjaxResult.success("已复制", caseService.copyCase(id));
    }

    @RequiresPermissions("test:case:delete")
    @PostMapping("/case/delete")
    public AjaxResult deleteCase(@RequestParam String id) {
        caseService.deleteCase(id);
        return AjaxResult.success("已移入回收站");
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/case/toggle")
    public AjaxResult toggleCase(@RequestParam String id,
                                 @RequestParam(defaultValue = "1") Integer enabled) {
        caseService.toggleCase(id, enabled);
        return AjaxResult.success("已更新");
    }

    @RequiresPermissions("test:case:edit")
    @PostMapping("/case/batch")
    public AjaxResult batch(@RequestBody TestCaseBatchDTO dto) {
        return AjaxResult.success("批量操作已完成", caseService.batch(dto));
    }

    @RequiresPermissions("test:case:list")
    @GetMapping("/case/recycle/page")
    public AjaxResult recyclePage(@RequestParam(defaultValue = "1") int pageNum,
                                  @RequestParam(defaultValue = "10") int pageSize,
                                  @RequestParam String libraryId,
                                  @RequestParam(required = false) String keyword) {
        PageInfo<TcCase> page = caseService.recyclePage(pageNum, pageSize, libraryId, keyword);
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal());
    }

    @RequiresPermissions("test:case:delete")
    @PostMapping("/case/recycle/restore")
    public AjaxResult restore(@RequestBody TestCaseIdsDTO dto) {
        int count = caseService.restoreCases(dto == null ? null : dto.getIds());
        return AjaxResult.success("已还原 " + count + " 条用例", count);
    }

    @RequiresPermissions("test:case:delete")
    @PostMapping("/case/recycle/purge")
    public AjaxResult purge(@RequestBody TestCaseIdsDTO dto) {
        int count = caseService.purgeCases(dto == null ? null : dto.getIds());
        return AjaxResult.success("已彻底删除 " + count + " 条用例", count);
    }

    @RequiresPermissions("test:case:delete")
    @PostMapping("/case/recycle/clear")
    public AjaxResult clearRecycle(@RequestParam String libraryId) {
        int count = caseService.clearRecycle(libraryId);
        return AjaxResult.success("已清空回收站，共删除 " + count + " 条用例", count);
    }

    @RequiresPermissions("test:case:import")
    @GetMapping("/case/import/template")
    public void downloadImportTemplate(HttpServletResponse response) {
        try {
            // 统一设置模板下载响应头
            DownloadWriter.writeHeaders(response, "用例导入模板.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", null);
            TestCaseImportRow sample = new TestCaseImportRow();
            sample.setModulePath("登录与权限/登录");
            sample.setTitle("管理员账号密码登录");
            sample.setPriority("P0");
            sample.setCaseType("FUNC");
            sample.setPrecondition("已存在可用账号");
            sample.setRemark("");
            sample.setStepNo("1");
            sample.setAction("打开登录页，输入账号密码点击登录");
            sample.setExpected("进入系统首页");
            sample.setMaintainerName("管理员");
            EasyExcel.write(response.getOutputStream(), TestCaseImportRow.class)
                    .sheet("用例导入模板")
                    .doWrite(Collections.singletonList(sample));
        } catch (Exception e) {
            throw new ServiceException("模板下载失败，请稍后重试");
        }
    }

    @RequiresPermissions("test:case:import")
    @PostMapping("/case/import")
    public AjaxResult importCases(@RequestParam("file") MultipartFile file,
                                  @RequestParam String libraryId,
                                  @RequestParam(required = false) String moduleId) {
        return AjaxResult.success("导入任务已创建，可在任务中心查看结果",
                asyncTaskService.submitTestCaseImport(file, libraryId, moduleId));
    }

    @RequiresPermissions("test:case:export")
    @PostMapping("/case/export")
    public AjaxResult exportCases(@RequestBody TestCaseExportDTO dto) {
        if (dto == null || dto.getLibraryId() == null || dto.getLibraryId().isBlank()) {
            throw new ServiceException("用例库 ID 不能为空");
        }
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                asyncTaskService.submitTestCaseExport(dto.getLibraryId(), dto.getIds(),
                        dto.getModuleId(), dto.getIncludeSub()));
    }
}
