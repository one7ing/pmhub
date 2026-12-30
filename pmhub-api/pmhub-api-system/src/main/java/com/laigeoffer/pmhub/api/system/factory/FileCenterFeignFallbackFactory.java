package com.laigeoffer.pmhub.api.system.factory;

import com.laigeoffer.pmhub.api.system.FileCenterFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 文件中心内部登记降级处理。
 */
@Component
public class FileCenterFeignFallbackFactory implements FallbackFactory<FileCenterFeignService> {

    private static final Logger log = LoggerFactory.getLogger(FileCenterFeignFallbackFactory.class);

    @Override
    public FileCenterFeignService create(Throwable throwable) {
        log.error("文件中心服务调用失败: {}", throwable.getMessage());
        return new FileCenterFeignService() {
            @Override
            public R<Void> register(FileCenterRecordDTO dto, String source) {
                return R.fail("登记文件台账失败：" + throwable.getMessage());
            }

            @Override
            public R<Void> remove(FileCenterRecordDTO dto, String source) {
                return R.fail("移除文件台账失败：" + throwable.getMessage());
            }
        };
    }
}