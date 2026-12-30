package com.laigeoffer.pmhub.workflow.notify.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.controller.BaseController;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 发件箱管理端点。
 * <p>
 * 存在的原因是：通知失败是给运维看的，不是给用户看的。
 * 老师审批成功了，邮件没发出去，他既不知道也不该被打扰——
 * 但如果没人知道，就等于悄悄丢了。所以必须有个地方能查、能重发。
 * <p>
 * 和落地投递任务页面（GET /workflow/landing/dispatch/page）是一对：
 * 一个盯"落地任务有没有送出去"，一个盯"通知发没发出去"。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/notify/outbox")
public class NotifyOutboxController extends BaseController {

    private final INotifyOutboxService outboxService;

    /**
     * 发件箱列表。
     *
     * @param status  0 待发 / 1 已发 / 2 待人工 / 3 已跳过，不传是全部
     * @param channel 渠道编码，不传是全部
     */
    @RequiresPermissions("workflow:notify:outbox")
    @GetMapping("/page")
    public TableDataInfo page(PageQuery pageQuery,
                              @RequestParam(required = false) Integer status,
                              @RequestParam(required = false) String channel) {
        IPage<NotifyOutbox> page = outboxService.page(pageQuery, status, channel);
        TableDataInfo data = new TableDataInfo(page.getRecords(), (int) page.getTotal());
        data.setCode(200);
        data.setMsg("查询成功");
        return data;
    }

    /**
     * 人工重发。
     * <p>
     * 仅失败待处理（status=2）记录允许重发，只重置为待发送，由下一轮任务发送。
     */
    @RequiresPermissions("workflow:notify:outbox")
    @PostMapping("/{id}/resend")
    public R<Boolean> resend(@PathVariable Long id) {
        return R.ok(outboxService.resend(id));
    }
}
