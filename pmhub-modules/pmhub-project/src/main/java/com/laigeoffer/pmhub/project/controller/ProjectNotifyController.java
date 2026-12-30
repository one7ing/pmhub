package com.laigeoffer.pmhub.project.controller;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyItemVO;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyQuery;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyStatsVO;
import com.laigeoffer.pmhub.project.service.IProjectNotifyService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 预警提醒。
 * <p>
 * 这张表以前只是"发企微消息前的去重记录"，只写不读——消息走企业微信，
 * 学校场景没有企微，所以写完就没人看。现在它同时是站内预警的数据源：
 * 定时任务写入，这个控制器负责查询、统计和状态流转。
 * <p>
 * 数据范围由服务端按角色判定，接口不接收学院/用户参数，
 * 否则改个参数就能看别人的预警。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/notify")
public class ProjectNotifyController {

    private final IProjectNotifyService notifyService;

    /**
     * 预警台账分页。
     */
    @RequiresPermissions("project:notify:list")
    @PostMapping("/page")
    public AjaxResult page(@RequestBody NotifyQuery query) {
        PageInfo<NotifyItemVO> page = notifyService.page(query);
        // 前端统一按 rows/total 取值，和其他列表保持一致
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal())
                .put("pageNum", page.getPageNum())
                .put("pageSize", page.getPageSize());
    }

    /**
     * 三张统计卡。筛选条件与列表一致，切项目/类型后卡片会跟着变。
     */
    @RequiresPermissions("project:notify:list")
    @PostMapping("/stats")
    public AjaxResult stats(@RequestBody(required = false) NotifyQuery query) {
        NotifyStatsVO vo = notifyService.stats(query == null ? new NotifyQuery() : query);
        return AjaxResult.success(vo);
    }

    /**
     * 批量标记已读。范围外的记录会被跳过，返回实际更新条数。
     */
    @RequiresPermissions("project:notify:read")
    @PostMapping("/read")
    public AjaxResult read(@RequestBody IdsRequest request) {
        int count = notifyService.markRead(request.getIds());
        return AjaxResult.success().put("count", count);
    }

    /**
     * 批量标记已处理。
     */
    @RequiresPermissions("project:notify:handle")
    @PostMapping("/handle")
    public AjaxResult handle(@RequestBody IdsRequest request) {
        int count = notifyService.markHandled(request.getIds());
        return AjaxResult.success().put("count", count);
    }

    /**
     * 我的提醒，给旧的入口用。
     */
    @RequiresPermissions("project:notify:list")
    @GetMapping("/my")
    public AjaxResult myNotify() {
        return AjaxResult.success(notifyService.myNotify());
    }

    @Data
    public static class IdsRequest {
        private List<String> ids;
    }
}
