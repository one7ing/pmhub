package com.laigeoffer.pmhub.monitor.instance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 实例发现与反查单元测试。
 * <p>
 * 重点是 SSRF 防护：前端只能回传 Nacos 清单里存在的 instanceKey，
 * 任意 host:port 必须在 resolve 阶段被拒绝。
 */
class MonitorInstanceServiceTest {

    private static final String SERVICE = "pmhub-project";
    private static final String HOST = "127.0.0.1";
    private static final int PORT = 6806;

    private DiscoveryClient discoveryClient;
    private ActuatorProxyClient proxyClient;
    private MonitorProperties properties;
    private MonitorInstanceService service;

    @BeforeEach
    void setUp() {
        discoveryClient = Mockito.mock(DiscoveryClient.class);
        proxyClient = Mockito.mock(ActuatorProxyClient.class);
        properties = new MonitorProperties();
        properties.setServiceWhitelist(List.of(SERVICE));

        ServiceInstance instance = Mockito.mock(ServiceInstance.class);
        when(instance.getHost()).thenReturn(HOST);
        when(instance.getPort()).thenReturn(PORT);
        when(discoveryClient.getInstances(SERVICE)).thenReturn(List.of(instance));
        when(discoveryClient.getInstances(Mockito.argThat(name -> !SERVICE.equals(name))))
                .thenReturn(Collections.emptyList());

        service = new MonitorInstanceService(discoveryClient, proxyClient, properties);
    }

    @Test
    @DisplayName("清单内的 instanceKey 能反查到实例")
    void resolveReturnsRefForRegisteredKey() {
        String key = InstanceRef.buildKey(SERVICE, HOST, PORT);

        InstanceRef ref = service.resolve(key);

        assertEquals(SERVICE, ref.serviceName());
        assertEquals("http://127.0.0.1:6806", ref.baseUrl());
    }

    @Test
    @DisplayName("清单外的 host:port 一律拒绝（SSRF 防护）")
    void resolveRejectsForeignKey() {
        assertThrows(IllegalArgumentException.class, () -> service.resolve("pmhub-project-10.0.0.1:6379"));
        assertThrows(IllegalArgumentException.class, () -> service.resolve("pmhub-unknown-127.0.0.1:6806"));
    }

    @Test
    @DisplayName("空 key 与空白 key 直接拒绝")
    void resolveRejectsBlankKey() {
        assertThrows(IllegalArgumentException.class, () -> service.resolve(null));
        assertThrows(IllegalArgumentException.class, () -> service.resolve("  "));
    }

    @Test
    @DisplayName("无实例的服务不出现在清单里")
    void listRefsSkipsServiceWithoutInstance() {
        when(discoveryClient.getInstances(SERVICE)).thenReturn(Collections.emptyList());

        assertTrue(service.listRefs().isEmpty());
    }

    @Test
    @DisplayName("未注册服务的实例清单返回空列表，而不是抛异常或跳过")
    void refsByServiceReturnsEmptyForUnregisteredService() {
        when(discoveryClient.getInstances(SERVICE)).thenReturn(Collections.emptyList());

        assertTrue(service.refsByService(SERVICE).isEmpty());
    }

    @Test
    @DisplayName("白名单外的服务名直接拒绝")
    void refsByServiceRejectsUnknownService() {
        assertThrows(IllegalArgumentException.class, () -> service.refsByService("pmhub-unknown"));
        assertThrows(IllegalArgumentException.class, () -> service.refsByService(" "));
        assertThrows(IllegalArgumentException.class, () -> service.refsByService(null));
    }

    @Test
    @DisplayName("按服务返回实例清单，instanceKey 格式为 service-host:port")
    void refsByServiceReturnsRegisteredInstances() {
        List<InstanceRef> refs = service.refsByService(SERVICE);

        assertEquals(1, refs.size());
        assertEquals("pmhub-project-127.0.0.1:6806", refs.get(0).instanceKey());
    }

    @Test
    @DisplayName("健康检查拿不到数据时状态为 unknown，不抛异常")
    void healthReturnsUnknownWhenActuatorUnreachable() {
        when(proxyClient.health(Mockito.any())).thenReturn(null);
        String key = InstanceRef.buildKey(SERVICE, HOST, PORT);

        assertEquals("unknown", service.health(service.resolve(key)).getStatus());
    }

    @Test
    @DisplayName("运行态系统 CPU 指标从 0~1 换算为百分比")
    void runtimeScalesCpuRatioToPercent() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            if (MetricCatalog.SYSTEM_CPU.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":0.37}]}");
            }
            return null;
        });

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(37.0, runtime.getSystemCpuUsage());
    }

    @Test
    @DisplayName("运行态：jvm.gc.pause 按 COUNT / TOTAL_TIME / MAX 解析，不再取不存在的 VALUE")
    void runtimeParsesGcPauseTimerStatistics() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            if (MetricCatalog.GC_PAUSE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":["
                        + "{\"statistic\":\"COUNT\",\"value\":21},"
                        + "{\"statistic\":\"TOTAL_TIME\",\"value\":0.74},"
                        + "{\"statistic\":\"MAX\",\"value\":0.08}]}");
            }
            return null;
        });

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(21L, runtime.getGcCount());
        assertEquals(0.74, runtime.getGcPauseSeconds());
        assertEquals(0.08, runtime.getGcMaxPauseSeconds());
    }

    @Test
    @DisplayName("运行态：堆已提交、GC 后老年代存活与最大从白名单指标读取")
    void runtimeParsesHeapCommittedAndGcDataSizes() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            if (MetricCatalog.GC_LIVE_DATA_SIZE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":74448896}]}");
            }
            if (MetricCatalog.GC_MAX_DATA_SIZE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":134217728}]}");
            }
            return null;
        });
        when(proxyClient.metrics(Mockito.any(), anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            String tagValue = invocation.getArgument(3);
            if (MetricCatalog.JVM_MEMORY_COMMITTED.equals(metricName) && MetricCatalog.AREA_HEAP.equals(tagValue)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":268435456}]}");
            }
            return null;
        });

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(268435456L, runtime.getHeapCommittedBytes());
        assertEquals(74448896L, runtime.getGcLiveDataBytes());
        assertEquals(134217728L, runtime.getGcMaxDataBytes());
    }

    @Test
    @DisplayName("运行态：live.data.size 为 0 时用 GC 后老年代占比乘以老年代上限换算存活量")
    void runtimeFallsBackToAfterGcUsageWhenLiveDataSizeIsZero() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            if (MetricCatalog.GC_LIVE_DATA_SIZE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":0}]}");
            }
            if (MetricCatalog.GC_MAX_DATA_SIZE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":536870912}]}");
            }
            if (MetricCatalog.GC_MEMORY_USAGE_AFTER_GC.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":0.15539836883544922}]}");
            }
            return null;
        });

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(83428864L, runtime.getGcLiveDataBytes());
        assertEquals(536870912L, runtime.getGcMaxDataBytes());
    }

    @Test
    @DisplayName("运行态：老年代上限缺失时不按占比换算，保持原始 live.data.size")
    void runtimeSkipsAfterGcFallbackWhenMaxDataSizeMissing() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenAnswer(invocation -> {
            String metricName = invocation.getArgument(1);
            if (MetricCatalog.GC_LIVE_DATA_SIZE.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":0}]}");
            }
            if (MetricCatalog.GC_MEMORY_USAGE_AFTER_GC.equals(metricName)) {
                return objectMapper.readTree("{\"measurements\":[{\"statistic\":\"VALUE\",\"value\":0.25}]}");
            }
            return null;
        });

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(0L, runtime.getGcLiveDataBytes());
        assertEquals(null, runtime.getGcMaxDataBytes());
    }

    @Test
    @DisplayName("运行态：GC 指标缺失时字段为 null，不填 0")
    void runtimeLeavesGcFieldsNullWhenMetricMissing() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        when(proxyClient.health(Mockito.any())).thenReturn(objectMapper.readTree("{\"status\":\"UP\"}"));
        when(proxyClient.metrics(Mockito.any(), anyString())).thenReturn(null);

        RuntimeDTO runtime = service.runtime(service.resolve(InstanceRef.buildKey(SERVICE, HOST, PORT)));

        assertEquals(null, runtime.getGcCount());
        assertEquals(null, runtime.getGcPauseSeconds());
        assertEquals(null, runtime.getGcMaxPauseSeconds());
        assertEquals(null, runtime.getGcLiveDataBytes());
        assertEquals(null, runtime.getHeapCommittedBytes());
    }
}
