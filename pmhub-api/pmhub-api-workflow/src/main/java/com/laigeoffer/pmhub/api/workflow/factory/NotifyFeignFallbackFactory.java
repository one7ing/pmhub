package com.laigeoffer.pmhub.api.workflow.factory;

import com.laigeoffer.pmhub.api.workflow.NotifyFeignService;
import com.laigeoffer.pmhub.api.workflow.domain.PushNotifyDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 通知入队的降级处理。
 * <p>
 * 这里只记日志、返回 fail，不做补偿：调用方（预警扫描）本来就不该因为发不出通知而失败，
 * 未投递的记录仍留在预警台账里，人能看到。
 *
 * @author pmhub
 */
@Component
public class NotifyFeignFallbackFactory implements FallbackFactory<NotifyFeignService> {

    private static final Logger log = LoggerFactory.getLogger(NotifyFeignFallbackFactory.class);

    @Override
    public NotifyFeignService create(Throwable throwable) {
        log.error("通知入队服务调用失败:{}", throwable.getMessage());
        return new NotifyFeignService() {
            @Override
            public R<Void> enqueue(PushNotifyDTO dto, String source) {
                return R.fail("通知入队失败:" + throwable.getMessage());
            }
        };
    }
}
