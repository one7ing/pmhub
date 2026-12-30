package com.laigeoffer.pmhub.api.system;

import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.api.system.factory.FileCenterFeignFallbackFactory;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.ServiceNameConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * 文件管理中心内部登记接口。
 */
@FeignClient(contextId = "fileCenterFeignService", value = ServiceNameConstants.SYSTEM_SERVICE,
        fallbackFactory = FileCenterFeignFallbackFactory.class)
public interface FileCenterFeignService {

    @PostMapping("/system/file-center/inner/register")
    R<Void> register(@RequestBody FileCenterRecordDTO dto,
                     @RequestHeader(SecurityConstants.FROM_SOURCE) String source);

    @PostMapping("/system/file-center/inner/remove")
    R<Void> remove(@RequestBody FileCenterRecordDTO dto,
                   @RequestHeader(SecurityConstants.FROM_SOURCE) String source);
}