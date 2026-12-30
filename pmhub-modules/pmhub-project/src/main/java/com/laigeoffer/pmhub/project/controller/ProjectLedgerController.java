package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerDetailVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerItemVO;
import com.laigeoffer.pmhub.project.service.IProjectLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 项目台账：跨项目汇总 + 项目内只读台账摘要。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/ledger")
public class ProjectLedgerController {

    private final IProjectLedgerService ledgerService;

    /**
     * 台账汇总分页。数据范围在服务端按角色判定，前端不传。
     *
     * @param runStage 视图筛选：1 进行中（含历史 2）、3 已结项、9 已终止，不传为全部
     */
    @RequiresPermissions("project:ledger:list")
    @GetMapping("/page")
    public AjaxResult page(@RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize,
                           @RequestParam(required = false) String keyword,
                           @RequestParam(required = false) Integer runStage,
                           @RequestParam(required = false) String leaderName,
                           @RequestParam(required = false) Long collegeId) {
        PageInfo<LedgerItemVO> page = ledgerService.pageLedger(pageNum, pageSize, keyword, runStage, leaderName, collegeId);
        // 前端统一按 rows/total 取值，和申报列表保持一致
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal())
                .put("pageNum", page.getPageNum())
                .put("pageSize", page.getPageSize());
    }

    /**
     * 项目详情「台账」Tab 只读摘要。
     */
    @RequiresPermissions("project:ledger:list")
    @GetMapping("/detail/{projectId}")
    public AjaxResult detail(@PathVariable String projectId) {
        LedgerDetailVO detail = ledgerService.detail(projectId);
        return AjaxResult.success(detail);
    }

    /**
     * 台账汇总 KPI。
     */
    @RequiresPermissions("project:ledger:list")
    @GetMapping("/stats")
    public AjaxResult stats() {
        return AjaxResult.success(ledgerService.stats());
    }
}
