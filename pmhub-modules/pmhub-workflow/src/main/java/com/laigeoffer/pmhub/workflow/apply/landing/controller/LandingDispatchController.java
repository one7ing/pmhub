package com.laigeoffer.pmhub.workflow.apply.landing.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.workflow.apply.landing.domain.ApplyLandingDispatch;
import com.laigeoffer.pmhub.workflow.apply.landing.service.IApplyLandingDispatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 申报服务投递任务管理接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/landing/dispatch")
public class LandingDispatchController {

    private final IApplyLandingDispatchService landingDispatchService;

    /**
     * 投递任务分页，支持状态和关键词筛选。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @param status   状态
     * @param keyword  关键词
     * @return 分页结果
     */
    @RequiresPermissions("workflow:landing:dispatch:list")
    @GetMapping("/page")
    public TableDataInfo page(@RequestParam(defaultValue = "1") Integer pageNum,
                              @RequestParam(defaultValue = "10") Integer pageSize,
                              @RequestParam(required = false) Integer status,
                              @RequestParam(required = false) String keyword) {
        // 1. 查询投递记录并转换为统一分页结构
        IPage<ApplyLandingDispatch> page = landingDispatchService.page(
                pageNum == null || pageNum < 1 ? 1 : pageNum,
                pageSize == null || pageSize < 1 ? 10 : pageSize,
                status, keyword);
        TableDataInfo data = new TableDataInfo(page.getRecords(), (int) page.getTotal());
        data.setCode(200);
        data.setMsg("查询成功");
        return data;
    }

    /**
     * 人工重新投递失败待人工的记录。
     *
     * @param id 投递记录 id
     * @return 是否已重新提交
     */
    @RequiresPermissions("workflow:landing:dispatch:resend")
    @PostMapping("/{id}/resend")
    public R<Boolean> resend(@PathVariable String id) {
        return R.ok(landingDispatchService.resend(id));
    }
}