package com.laigeoffer.pmhub.monitor.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Actuator 代理调用用的 RestTemplate。
 * <p>
 * 超时取自 {@link MonitorProperties}，避免慢实例长时间占住监控聚合线程。
 *
 * @author pmhub
 */
@Configuration
public class MonitorRestTemplateConfig {

    @Bean
    public RestTemplate monitorRestTemplate(MonitorProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return new RestTemplate(factory);
    }
}
