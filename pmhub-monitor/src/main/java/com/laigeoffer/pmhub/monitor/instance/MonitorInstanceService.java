package com.laigeoffer.pmhub.monitor.instance;

import com.fasterxml.jackson.databind.JsonNode;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.instance.dto.HealthDTO;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 实例发现与运行态聚合。
 * <p>
 * 从 Nacos 取白名单服务的实例清单，代理读取 Actuator；单实例失败只把该实例置为
 * UNKNOWN，不影响其余实例。instanceKey 必须命中注册清单，不接受前端传入的任意地址。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class MonitorInstanceService {

    private final DiscoveryClient discoveryClient;
    private final ActuatorProxyClient proxyClient;
    private final MonitorProperties properties;

    public MonitorInstanceService(DiscoveryClient discoveryClient,
                                  ActuatorProxyClient proxyClient,
                                  MonitorProperties properties) {
        this.discoveryClient = discoveryClient;
        this.proxyClient = proxyClient;
        this.properties = properties;
    }

    /**
     * 白名单内全部服务的实例定位清单。
     */
    public List<InstanceRef> listRefs() {
        List<InstanceRef> refs = new ArrayList<>();
        for (String serviceName : properties.getServiceWhitelist()) {
            refs.addAll(refsByService(serviceName));
        }
        return refs;
    }

    /**
     * 按服务名取实例定位清单。
     * <p>
     * 只允许白名单内的服务；Nacos 暂时查不到实例时返回空列表，
     * 由调用方按未注册占位处理，而不是把整个服务漏掉。
     *
     * @param serviceName 注册服务名
     * @return 该服务的实例清单；未注册时为空列表
     */
    public List<InstanceRef> refsByService(String serviceName) {
        if (serviceName == null || serviceName.isBlank()
                || !properties.getServiceWhitelist().contains(serviceName)) {
            throw new IllegalArgumentException("服务不在监控白名单内: " + serviceName);
        }
        List<InstanceRef> refs = new ArrayList<>();
        List<ServiceInstance> instances = discoveryClient.getInstances(serviceName);
        if (instances == null || instances.isEmpty()) {
            return refs;
        }
        for (ServiceInstance instance : instances) {
            String key = InstanceRef.buildKey(serviceName, instance.getHost(), instance.getPort());
            refs.add(new InstanceRef(serviceName, key, instance.getHost(), instance.getPort()));
        }
        return refs;
    }

    /**
     * 按 instanceKey 反查实例；未命中清单抛出 {@link IllegalArgumentException}，
     * 防止前端构造任意 host:port 让 monitor 去代理（SSRF）。
     */
    public InstanceRef resolve(String instanceKey) {
        if (instanceKey == null || instanceKey.isBlank()) {
            throw new IllegalArgumentException("instanceKey 不能为空");
        }
        return listRefs().stream()
                .filter(ref -> ref.instanceKey().equals(instanceKey))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("实例不存在或不在监控白名单内: " + instanceKey));
    }

    /**
     * 单实例健康明细。
     */
    public HealthDTO health(InstanceRef ref) {
        JsonNode node = proxyClient.health(ref);
        HealthDTO dto = new HealthDTO();
        if (node == null) {
            dto.setStatus(InstanceStatus.UNKNOWN.getCode());
            return dto;
        }
        dto.setStatus(text(node, "status"));
        List<HealthDTO.Component> components = new ArrayList<>();
        JsonNode componentsNode = node.path("components");
        componentsNode.fieldNames().forEachRemaining(name -> {
            JsonNode componentNode = componentsNode.path(name);
            HealthDTO.Component component = new HealthDTO.Component();
            component.setName(name);
            component.setStatus(componentNode.path("status").asText("UNKNOWN"));
            component.setDetail(detailSummary(componentNode.path("details")));
            components.add(component);
        });
        dto.setComponents(components);
        return dto;
    }

    /**
     * 单实例运行态汇总。
     * <p>
     * 状态只由 health 决定；单个指标读不到（例如 Druid 没有 hikaricp 指标、Linux 才有的 load）
     * 记为 null，不影响其余字段，也不把实例判成异常。
     */
    public RuntimeDTO runtime(InstanceRef ref) {
        RuntimeDTO dto = new RuntimeDTO();
        dto.setStatus(InstanceStatus.UNKNOWN.getCode());

        HealthDTO health;
        try {
            health = health(ref);
            dto.setStatus(normalizeStatus(health.getStatus()));
            dto.setHealthStatus(health.getStatus());
        } catch (Exception e) {
            log.warn("[monitor] 实例 {} 健康检查失败: {}", ref.instanceKey(), e.getMessage());
            dto.setMessage("连接失败");
            return dto;
        }

        dto.setRunningSeconds(toLong(value(optionalMetric(ref, MetricCatalog.PROCESS_UPTIME))));

        dto.setHeapUsedBytes(toLong(value(optionalMetric(ref, MetricCatalog.JVM_MEMORY_USED,
                MetricCatalog.TAG_AREA, MetricCatalog.AREA_HEAP))));
        dto.setHeapMaxBytes(toLong(value(optionalMetric(ref, MetricCatalog.JVM_MEMORY_MAX,
                MetricCatalog.TAG_AREA, MetricCatalog.AREA_HEAP))));
        dto.setHeapCommittedBytes(toLong(value(optionalMetric(ref, MetricCatalog.JVM_MEMORY_COMMITTED,
                MetricCatalog.TAG_AREA, MetricCatalog.AREA_HEAP))));
        dto.setNonHeapUsedBytes(toLong(value(optionalMetric(ref, MetricCatalog.JVM_MEMORY_USED,
                MetricCatalog.TAG_AREA, MetricCatalog.AREA_NON_HEAP))));

        // jvm.gc.pause 是 Timer 指标，没有 VALUE 统计项，必须按 COUNT / TOTAL_TIME / MAX 取
        JsonNode gcPause = optionalMetric(ref, MetricCatalog.GC_PAUSE);
        dto.setGcCount(toLong(statistic(gcPause, "COUNT")));
        dto.setGcPauseSeconds(statistic(gcPause, "TOTAL_TIME"));
        dto.setGcMaxPauseSeconds(statistic(gcPause, "MAX"));
        Long gcLiveDataBytes = toLong(value(optionalMetric(ref, MetricCatalog.GC_LIVE_DATA_SIZE)));
        Long gcMaxDataBytes = toLong(value(optionalMetric(ref, MetricCatalog.GC_MAX_DATA_SIZE)));
        // jvm.gc.live.data.size 在只发生 Young GC 的服务上会一直是 0，此时用最近一次 GC 后老年代占比 × 老年代上限换算存活量
        if ((gcLiveDataBytes == null || gcLiveDataBytes <= 0) && gcMaxDataBytes != null && gcMaxDataBytes > 0) {
            Double afterGcUsage = value(optionalMetric(ref, MetricCatalog.GC_MEMORY_USAGE_AFTER_GC));
            if (afterGcUsage != null && afterGcUsage >= 0) {
                gcLiveDataBytes = Math.round(afterGcUsage * gcMaxDataBytes);
            }
        }
        dto.setGcLiveDataBytes(gcLiveDataBytes);
        dto.setGcMaxDataBytes(gcMaxDataBytes);

        dto.setThreadLive(toInt(value(optionalMetric(ref, MetricCatalog.THREAD_LIVE))));
        dto.setThreadDaemon(toInt(value(optionalMetric(ref, MetricCatalog.THREAD_DAEMON))));
        dto.setThreadPeak(toInt(value(optionalMetric(ref, MetricCatalog.THREAD_PEAK))));

        dto.setSystemCpuUsage(percentScale(value(optionalMetric(ref, MetricCatalog.SYSTEM_CPU))));

        return dto;
    }

    /**
     * 读取可选指标：Actuator 返回 404（该服务没有这个指标）或读超时都只记 null。
     */
    private JsonNode optionalMetric(InstanceRef ref, String metricName) {
        try {
            return proxyClient.metrics(ref, metricName);
        } catch (Exception e) {
            log.debug("[monitor] 实例 {} 指标 {} 不可用: {}", ref.instanceKey(), metricName, e.getMessage());
            return null;
        }
    }

    /**
     * 读取可选的带标签指标，异常时返回 null。
     */
    private JsonNode optionalMetric(InstanceRef ref, String metricName, String tagKey, String tagValue) {
        try {
            return proxyClient.metrics(ref, metricName, tagKey, tagValue);
        } catch (Exception e) {
            log.debug("[monitor] 实例 {} 指标 {}[{}={}] 不可用: {}",
                    ref.instanceKey(), metricName, tagKey, tagValue, e.getMessage());
            return null;
        }
    }

    // ===== 指标取值辅助 =====

    /** 取 measurements 中 statistic=VALUE 的数值；无值返回 null。 */
    private Double value(JsonNode metrics) {
        if (metrics == null) {
            return null;
        }
        JsonNode measurements = metrics.path("measurements");
        if (!measurements.isArray()) {
            return null;
        }
        for (JsonNode measurement : measurements) {
            if ("VALUE".equals(text(measurement, "statistic"))) {
                JsonNode valueNode = measurement.path("value");
                return valueNode.isMissingNode() || valueNode.isNull() ? null : valueNode.asDouble();
            }
        }
        return null;
    }

    /**
     * 取 measurements 中指定统计项的数值（例如 COUNT / TOTAL_TIME / MAX）；没有则返回 null。
     */
    private Double statistic(JsonNode metrics, String statisticName) {
        if (metrics == null || statisticName == null) {
            return null;
        }
        JsonNode measurements = metrics.path("measurements");
        if (!measurements.isArray()) {
            return null;
        }
        for (JsonNode measurement : measurements) {
            if (statisticName.equals(text(measurement, "statistic"))) {
                JsonNode valueNode = measurement.path("value");
                return valueNode.isMissingNode() || valueNode.isNull() ? null : valueNode.asDouble();
            }
        }
        return null;
    }

    /** CPU 指标原始为 0~1，转 0~100。 */
    private Double percentScale(Double ratio) {
        return ratio == null ? null : Math.min(100.0, ratio * 100.0);
    }

    private Long toLong(Double value) {
        return value == null ? null : value.longValue();
    }

    private Integer toInt(Double value) {
        return value == null ? null : value.intValue();
    }

    private String normalizeStatus(String healthStatus) {
        if ("UP".equalsIgnoreCase(healthStatus)) {
            return InstanceStatus.UP.getCode();
        }
        if ("DOWN".equalsIgnoreCase(healthStatus)) {
            return InstanceStatus.DOWN.getCode();
        }
        return InstanceStatus.UNKNOWN.getCode();
    }

    private String text(JsonNode node, String field) {
        return node == null ? null : node.path(field).asText(null);
    }

    /**
     * 健康组件明细摘要。
     * <p>
     * Actuator 的 details 是任意 JSON，直接 toString 前端会看到一长串原始字段；
     * 这里只挑标量字段拼成 {@code key=value}，磁盘额外换算成「剩余/总量」，
     * 嵌套对象直接跳过，避免把内部结构透到页面上。
     */
    private String detailSummary(JsonNode details) {
        if (details == null || details.isMissingNode() || details.isNull() || !details.isObject()) {
            return null;
        }
        if (details.has("total") && details.has("free")) {
            long total = details.path("total").asLong(0);
            long free = details.path("free").asLong(0);
            long usedPercent = total > 0 ? (total - free) * 100L / total : 0L;
            return "已用 " + usedPercent + "%（剩余 " + humanBytes(free) + " / 共 " + humanBytes(total) + "）";
        }
        List<String> parts = new ArrayList<>();
        details.fieldNames().forEachRemaining(name -> {
            JsonNode value = details.path(name);
            if (value.isValueNode()) {
                parts.add(name + "=" + value.asText());
            }
        });
        if (parts.isEmpty()) {
            return null;
        }
        String joined = String.join(", ", parts);
        return joined.length() > 100 ? joined.substring(0, 100) + "…" : joined;
    }

    /** 字节数转 MB / GB 文本。 */
    private String humanBytes(long bytes) {
        long gb = bytes / (1024L * 1024L * 1024L);
        if (gb > 0) {
            return gb + " GB";
        }
        return (bytes / (1024L * 1024L)) + " MB";
    }
}
