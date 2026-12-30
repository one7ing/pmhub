package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.async.AsyncTaskService;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.dto.TestReportRenameDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestReportSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestReportSummaryDTO;
import com.laigeoffer.pmhub.project.service.ITestReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试报告接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/test/report")
public class TestReportController {

    private final ITestReportService reportService;
    private final AsyncTaskService asyncTaskService;

    @RequiresPermissions("test:report:list")
    @GetMapping("/page")
    public AjaxResult page(@RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize,
                           @RequestParam(required = false) String projectId,
                           @RequestParam(required = false) String keyword,
                           @RequestParam(required = false) String sort) {
        PageInfo<TcReport> page = reportService.pageReports(pageNum, pageSize, projectId, keyword, sort);
        return AjaxResult.success().put("rows", page.getList()).put("total", page.getTotal());
    }

    @RequiresPermissions("test:report:list")
    @GetMapping("/detail/{id}")
    public AjaxResult detail(@PathVariable String id) {
        return AjaxResult.success(reportService.reportDetail(id));
    }

    @RequiresPermissions("test:report:edit")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody TestReportSaveDTO dto) {
        return AjaxResult.success("保存成功", reportService.saveReport(dto));
    }

    @RequiresPermissions("test:report:edit")
    @PostMapping("/summary")
    public AjaxResult updateSummary(@RequestBody TestReportSummaryDTO dto) {
        if (dto == null || dto.getId() == null || dto.getId().isBlank()) {
            throw new ServiceException("报告 ID 不能为空");
        }
        reportService.updateSummary(dto.getId(), dto.getSummary());
        return AjaxResult.success("总结已保存");
    }

    @RequiresPermissions("test:report:edit")
    @PostMapping("/rename")
    public AjaxResult rename(@RequestBody TestReportRenameDTO dto) {
        if (dto == null) {
            throw new ServiceException("报告信息不能为空");
        }
        reportService.rename(dto.getId(), dto.getName());
        return AjaxResult.success("名称已更新");
    }

    @RequiresPermissions("test:report:export")
    @PostMapping("/export")
    public AjaxResult export(@RequestParam String id) {
        return AjaxResult.success("导出任务已创建，可在任务中心下载", asyncTaskService.submitTestReportExport(id));
    }

    @RequiresPermissions("test:report:delete")
    @PostMapping("/delete")
    public AjaxResult delete(@RequestParam String id) {
        reportService.deleteReport(id);
        return AjaxResult.success("报告已删除");
    }
}
