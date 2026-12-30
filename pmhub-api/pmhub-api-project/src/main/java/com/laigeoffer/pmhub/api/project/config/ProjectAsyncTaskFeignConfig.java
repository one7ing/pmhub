package com.laigeoffer.pmhub.api.project.config;

import feign.Request;
import org.springframework.context.annotation.Bean;

/**
 * 任务中心调用 project 服务的 Feign 短超时配置：connect 1s / read 2s，避免单源慢拖垮聚合接口。
 *
 * @author pmhub
 */
public class ProjectAsyncTaskFeignConfig {

    @Bean
    public Request.Options projectAsyncTaskRequestOptions() {
        return new Request.Options(1000, 2000);
    }
}