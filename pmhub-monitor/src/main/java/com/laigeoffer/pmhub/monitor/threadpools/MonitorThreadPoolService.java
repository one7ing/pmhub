package com.laigeoffer.pmhub.monitor.threadpools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.internal.InternalEndpointSupport;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * 按实例聚合业务线程池指标。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class MonitorThreadPoolService {

    private static final String INNER_PATH = "/inner/monitor/thread-pools";

    private final MonitorInstanceService instanceService;
    private final RestTemplate monitorRestTemplate;
    private final ObjectMapper objectMapper;

    public MonitorThreadPoolService(MonitorInstanceService instanceService,
                                    RestTemplate monitorRestTemplate,
                                    ObjectMapper objectMapper) {
        this.instanceService = instanceService;
        this.monitorRestTemplate = monitorRestTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询指定实例的线程池实时指标。
     */
    public ThreadPoolInstanceVO list(String instanceKey) {
        InstanceRef ref = instanceService.resolve(instanceKey);
        String servicePrefix = ref.serviceName() == null
                ? "" : ref.serviceName().replaceFirst("^pmhub-", "");
        URI uri = UriComponentsBuilder.fromHttpUrl(
                        ref.baseUrl() + "/" + servicePrefix + INNER_PATH)
                .build()
                .encode()
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.set(SecurityConstants.FROM_SOURCE, SecurityConstants.INNER);

        try {
            ResponseEntity<JsonNode> response = monitorRestTemplate.exchange(
                    uri, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
            JsonNode body = response.getBody();

            if (body != null && body.path("code").asInt() == 200) {
                List<ThreadPoolMetricVO> pools = new ArrayList<>();
                JsonNode data = body.path("data");
                if (data.isArray()) {
                    for (JsonNode item : data) {
                        ThreadPoolMetricVO pool = objectMapper.treeToValue(item, ThreadPoolMetricVO.class);
                        if (pool != null) {
                            pools.add(pool);
                        }
                    }
                }
                return ThreadPoolInstanceVO.ok(pools);
            }

            if (InternalEndpointSupport.isMissingResponse(body)) {
                return ThreadPoolInstanceVO.unsupported();
            }
            String message = body == null ? "服务无响应" : body.path("msg").asText("线程池指标读取失败");
            return ThreadPoolInstanceVO.unavailable(message);
        } catch (Exception e) {
            if (InternalEndpointSupport.isMissingException(e)) {
                log.debug("[monitor] 实例 {} 未接入线程池指标", ref.instanceKey());
                return ThreadPoolInstanceVO.unsupported();
            }
            log.warn("[monitor] 实例 {} 线程池指标读取失败: {}", ref.instanceKey(), e.getMessage());
            return ThreadPoolInstanceVO.unavailable("线程池指标暂时不可用，请稍后刷新");
        }
    }
}
