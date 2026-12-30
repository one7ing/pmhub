package com.laigeoffer.pmhub.api.workflow;

import com.laigeoffer.pmhub.api.workflow.domain.PushNotifyDTO;
import com.laigeoffer.pmhub.api.workflow.factory.NotifyFeignFallbackFactory;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.ServiceNameConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * 外部通知入队。给审批之外的业务（任务与材料预警）用。
 * <p>
 * 调用方只需要"把这条通知记下来"，发不发得出去是 workflow 的事：
 * 入队即成功，之后由 outbox 定时任务按渠道投递并退避重试。
 * 所以调用方拿到 fail 也<b>不要</b>回滚业务，这是和站内记录的本质区别。
 *
 * @author pmhub
 */
@FeignClient(contextId = "notifyFeignService", value = ServiceNameConstants.WORKFLOW_SERVICE,
        fallbackFactory = NotifyFeignFallbackFactory.class)
public interface NotifyFeignService {

    /**
     * 入队一条外部通知。
     *
     * @param dto    通知内容
     * @param source 内部调用标记
     */
    @PostMapping("/workflow/notify/inner/enqueue")
    R<Void> enqueue(@RequestBody PushNotifyDTO dto, @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}
