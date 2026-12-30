package com.laigeoffer.pmhub.workflow.notify.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.controller.BaseController;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyMessage;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内通知接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/notify")
public class NotifyController extends BaseController {

    private final INotifyService notifyService;

    /**
     * 当前用户的站内通知列表。
     *
     * @param readFlag 0 未读 / 1 已读 / 不传就是全部
     */
    @RequiresPermissions("workflow:notify:list")
    @GetMapping("/page")
    public TableDataInfo page(PageQuery pageQuery,
                              @RequestParam(required = false) Integer readFlag) {
        IPage<NotifyMessage> page = notifyService.pageMine(pageQuery, readFlag);
        TableDataInfo data = new TableDataInfo(page.getRecords(), (int) page.getTotal());
        data.setCode(200);
        data.setMsg("查询成功");
        return data;
    }

    /**
     * 标记本人通知已读。
     */
    @RequiresPermissions("workflow:notify:read")
    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable String id) {
        notifyService.markRead(id);
        return R.ok();
    }

    /**
     * 当前用户未读通知数。
     */
    @RequiresPermissions("workflow:notify:list")
    @GetMapping("/unread-count")
    public R<Integer> unreadCount() {
        return R.ok(notifyService.countUnread());
    }
}