package com.laigeoffer.pmhub.system.controller;

import com.laigeoffer.pmhub.base.core.annotation.Log;
import com.laigeoffer.pmhub.base.core.core.controller.BaseController;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysOperLog;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.base.core.enums.BusinessType;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.system.async.SysAsyncTask;
import com.laigeoffer.pmhub.system.async.SysExportBizTypeEnum;
import com.laigeoffer.pmhub.system.async.SystemExportService;
import com.laigeoffer.pmhub.system.service.ISysOperLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletResponse;
import java.util.List;

/**
 * 操作日志记录
 *
 * @author canghe
 */
@RestController
@RequestMapping("/system/monitor/operlog")
public class SysOperlogController extends BaseController {
    @Autowired
    private ISysOperLogService operLogService;

    @Autowired
    private SystemExportService exportService;

    @RequiresPermissions("monitor:operlog:list")
    @GetMapping("/list")
    public TableDataInfo list(SysOperLog operLog) {
        startPage();
        List<SysOperLog> list = operLogService.selectOperLogList(operLog);
        return getDataTable(list);
    }

    @Log(title = "操作日志", businessType = BusinessType.EXPORT)
    @RequiresPermissions("monitor:operlog:export")
    @PostMapping("/export")
    public AjaxResult export(@RequestBody(required = false) SysOperLog operLog) {
        SysAsyncTask task = exportService.submit(SysExportBizTypeEnum.SYS_OPERLOG_EXPORT, operLog);
        return AjaxResult.success("导出任务已创建", task);
    }

    @Log(title = "操作日志", businessType = BusinessType.DELETE)
    @RequiresPermissions("monitor:operlog:remove")
    @DeleteMapping("/{operIds}")
    public AjaxResult remove(@PathVariable Long[] operIds) {
        return toAjax(operLogService.deleteOperLogByIds(operIds));
    }

    @Log(title = "操作日志", businessType = BusinessType.CLEAN)
    @RequiresPermissions("monitor:operlog:remove")
    @DeleteMapping("/clean")
    public AjaxResult clean() {
        operLogService.cleanOperLog();
        return success();
    }

    /**
     * 内部服务保存操作日志。
     */
    @InnerAuth
    @PostMapping
    public R<Boolean> add(@RequestBody SysOperLog operLog) {
        // 空日志直接返回失败，避免写入无效记录
        if (operLog == null) {
            return R.fail("操作日志不能为空");
        }
        // 写入操作日志表
        operLogService.insertOperlog(operLog);
        return R.ok(Boolean.TRUE);
    }
}
