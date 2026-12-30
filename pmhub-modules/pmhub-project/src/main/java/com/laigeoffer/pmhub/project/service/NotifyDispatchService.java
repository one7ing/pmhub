package com.laigeoffer.pmhub.project.service;

import com.laigeoffer.pmhub.api.workflow.NotifyFeignService;
import com.laigeoffer.pmhub.api.workflow.domain.PushNotifyDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 预警外部投递。
 * <p>
 * 站内提醒由预警台账表本身承担（页面能查到就够了），这里只负责"顺手发一封外部通知"：
 * 邮件、企微这类渠道由 workflow 的发件箱统一管理，投递失败自动退避重试。
 * <p>
 * <b>所有异常都在这里吞掉。</b>发不出通知绝不能让扫描任务失败——
 * 预警记录已经落库了，人打开页面照样看得到，外部渠道只是锦上添花。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotifyDispatchService {

    private final NotifyFeignService notifyFeignService;

    /**
     * 入队一条外部通知。调用方不需要处理返回值。
     */
    public void push(String bizType, String bizId, Long receiverId, String receiverName,
                     String title, String content) {
        if (receiverId == null) {
            return;
        }
        try {
            PushNotifyDTO dto = new PushNotifyDTO();
            dto.setBizType(bizType);
            dto.setBizId(bizId);
            dto.setRound(1);
            dto.setReceiverId(receiverId);
            dto.setReceiverName(receiverName);
            dto.setTitle(title);
            dto.setContent(content);
            R<Void> result = notifyFeignService.enqueue(dto, SecurityConstants.INNER);
            if (result == null || !Objects.equals(result.getCode(), 200)) {
                log.warn("[预警] 外部通知入队失败 bizId={}, receiver={}, msg={}",
                        bizId, receiverId, result == null ? "无响应" : result.getMsg());
            }
        } catch (Exception e) {
            log.warn("[预警] 外部通知入队异常 bizId={}, receiver={}", bizId, receiverId, e);
        }
    }
}
