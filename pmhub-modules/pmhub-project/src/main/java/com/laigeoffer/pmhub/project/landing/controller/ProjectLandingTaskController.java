package com.laigeoffer.pmhub.project.landing.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskPageVO;
import com.laigeoffer.pmhub.project.landing.service.ProjectLandingTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 项目服务落地任务管理接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/landing/task")
public class ProjectLandingTaskController {

    private final ProjectLandingTaskService projectLandingTaskService;

    /**
     * 落地任务分页，支持状态、终审动作、关键词筛选。
     *
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @param status     状态
     * @param postAction 终审动作
     * @param keyword    关键词
     * @return 分页结果
     */
    @RequiresPermissions("project:landing:task:list")
    @GetMapping("/page")
    public TableDataInfo page(@RequestParam(defaultValue = "1") Integer pageNum,
                              @RequestParam(defaultValue = "10") Integer pageSize,
                              @RequestParam(required = false) Integer status,
                              @RequestParam(required = false) String postAction,
                              @RequestParam(required = false) String keyword) {
        // 查询任务并转换为项目统一分页结构
        IPage<LandingTaskPageVO> page = projectLandingTaskService.page(
                pageNum == null || pageNum < 1 ? 1 : pageNum,
                pageSize == null || pageSize < 1 ? 10 : pageSize,
                status, postAction, keyword);
        TableDataInfo data = new TableDataInfo(page.getRecords(), (int) page.getTotal());
        data.setCode(200);
        data.setMsg("查询成功");
        return data;
    }

    /**
     * 人工重试失败转人工的落地任务。
     *
     * @param id 任务 id
     * @return 是否已重新提交
     */
    @RequiresPermissions("project:landing:task:retry")
    @PostMapping("/{id}/retry")
    public R<Boolean> retry(@PathVariable String id) {
        return R.ok(projectLandingTaskService.manualRetry(id));
    }
}