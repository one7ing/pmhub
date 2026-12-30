package com.laigeoffer.pmhub.workflow.notify.controller;

import com.laigeoffer.pmhub.api.workflow.domain.PushNotifyDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 只给内部服务调用的通知入队接口。
 * <p>
 * 单独一个类而不塞进 NotifyOutboxController，理由和 InnerProjectController 一样：
 * 这里是 @InnerAuth 的内部接口，不能用 SecurityUtils、不依赖登录态，
 * 混在管理端点里，下次有人加方法顺手写一句 SecurityUtils.getUserId() 就炸了。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/notify/inner")
public class InnerNotifyController {

    private final INotifyOutboxService outboxService;

    /**
     * 入队一条外部通知。
     * <p>
     * 永远返回 ok：入队失败在服务内部已经记了日志，回 fail 只会让调用方的扫描任务
     * 跟着报错。通知发不出去不该阻塞"预警已经生成"这个事实。
     */
    @InnerAuth
    @PostMapping("/enqueue")
    public R<Void> enqueue(@RequestBody PushNotifyDTO dto) {
        outboxService.enqueueRaw(dto.getBizType(), dto.getBizId(),
                dto.getRound() == null ? 1 : dto.getRound(),
                dto.getReceiverId(), dto.getReceiverName(), dto.getTitle(), dto.getContent());
        return R.ok();
    }
}
