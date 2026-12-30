package com.laigeoffer.pmhub.api.workflow.config;

import feign.Request;
import org.springframework.context.annotation.Bean;

/**
 * 任务中心调用 workflow 服务的 Feign 短超时配置：connect 1s / read 2s。
 *
 * @author pmhub
 */
public class WorkflowAsyncTaskFeignConfig {

    @Bean
    public Request.Options workflowAsyncTaskRequestOptions() {
        return new Request.Options(1000, 2000);
    }
}