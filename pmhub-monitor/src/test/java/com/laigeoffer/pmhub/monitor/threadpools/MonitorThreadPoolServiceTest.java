package com.laigeoffer.pmhub.monitor.threadpools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link MonitorThreadPoolService} 降级与解析测试。
 */
class MonitorThreadPoolServiceTest {

    private static final String KEY = "pmhub-workflow-127.0.0.1:6808";

    private MonitorInstanceService instanceService;
    private RestTemplate restTemplate;
    private MonitorThreadPoolService service;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final InstanceRef ref = new InstanceRef(
            "pmhub-workflow", KEY, "127.0.0.1", 6808);

    @BeforeEach
    void setUp() {
        instanceService = mock(MonitorInstanceService.class);
        restTemplate = mock(RestTemplate.class);
        when(instanceService.resolve(KEY)).thenReturn(ref);
        service = new MonitorThreadPoolService(instanceService, restTemplate, objectMapper);
    }

    @Test
    void shouldParseThreadPoolList() throws Exception {
        JsonNode body = objectMapper.readTree(
                "{\"code\":200,\"data\":[{\"beanName\":\"notifyOutboxExecutor\",\"activeCount\":2}]}");
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(JsonNode.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));

        ThreadPoolInstanceVO result = service.list(KEY);

        assertTrue(result.isSupported());
        assertTrue(result.isAvailable());
        assertEquals(1, result.getList().size());
        assertEquals("notifyOutboxExecutor", result.getList().get(0).getBeanName());
        assertEquals(2, result.getList().get(0).getActiveCount());
    }

    @Test
    void shouldTreatGatewayWrappedNotFoundAsUnsupported() throws Exception {
        JsonNode body = objectMapper.readTree("{\"code\":500,\"msg\":\"404 NOT_FOUND\"}");
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(JsonNode.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));

        ThreadPoolInstanceVO result = service.list(KEY);

        assertFalse(result.isSupported());
        assertFalse(result.isAvailable());
    }

    @Test
    void shouldDegradeWhenHttpNotFound() {
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(JsonNode.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        ThreadPoolInstanceVO result = service.list(KEY);

        assertFalse(result.isSupported());
        assertFalse(result.isAvailable());
    }

    @Test
    void shouldReturnUnavailableWhenRemoteFails() {
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(JsonNode.class)))
                .thenThrow(new IllegalStateException("read timeout"));

        ThreadPoolInstanceVO result = service.list(KEY);

        assertTrue(result.isSupported());
        assertFalse(result.isAvailable());
        assertEquals("线程池指标暂时不可用，请稍后刷新", result.getMessage());
    }
}
