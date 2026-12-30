package com.laigeoffer.pmhub.monitor.instance;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Actuator 直连代理客户端。
 * <p>
 * 只按 {@link InstanceRef} 定位到 Nacos 清单内的实例，拼接 {@code /actuator/**} 路径读取；
 * 不做指标名透传，可读取的端点与指标在 service 层白名单固定。
 * <p>
 * 调用异常直接向上抛，由 service 捕获后把实例置为 UNKNOWN，不在此处吞掉或伪造数据。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class ActuatorProxyClient {

    private final RestTemplate monitorRestTemplate;

    public ActuatorProxyClient(RestTemplate monitorRestTemplate) {
        this.monitorRestTemplate = monitorRestTemplate;
    }

    /** 健康端点 */
    public JsonNode health(InstanceRef ref) {
        return exchange(ref, "/actuator/health");
    }

    /** 指标端点，metricName 为白名单内的固定指标名 */
    public JsonNode metrics(InstanceRef ref, String metricName) {
        return exchange(ref, "/actuator/metrics/" + metricName);
    }

    /**
     * 带标签过滤的指标端点。
     *
     * @param ref       实例定位
     * @param metricName 白名单指标名
     * @param tagKey   标签键，如 area、status
     * @param tagValue 标签值
     */
    public JsonNode metrics(InstanceRef ref, String metricName, String tagKey, String tagValue) {
        String path = "/actuator/metrics/" + metricName + "?tag=" + tagKey + ":" + tagValue;
        return exchange(ref, path);
    }

    /**
     * 通用 JSON 端点调用。
     *
     * @param ref 实例定位
     * @param path actuator 下的路径，以 / 开头
     * @return 响应 JSON 树
     */
    public JsonNode exchange(InstanceRef ref, String path) {
        String url = ref.baseUrl() + path;
        log.debug("[monitor] 代理读取 {} {}", ref.serviceName(), path);
        return monitorRestTemplate.getForObject(url, JsonNode.class);
    }
}