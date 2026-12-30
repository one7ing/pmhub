package com.laigeoffer.pmhub.monitor.dashboard;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.dashboard.dto.AttentionItemVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.DashboardKpiVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.DashboardVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.InstanceMonitorVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.MaxHeapServiceVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.PoolMonitorVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.PoolSummaryVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.ServiceMonitorVO;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import com.laigeoffer.pmhub.monitor.threadpools.MonitorThreadPoolService;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * 监控中心聚合服务。
 * <p>
 * 只聚合服务状态、线程池、JVM 内存三类数据：并行扇出各实例的运行时与线程池，
 * 单实例失败只降级该实例；总览与服务详情分别按 {@code dashboardCacheSeconds} 缓存。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class DashboardService {

    private static final String STATUS_UP = "UP";
    private static final String STATUS_DEGRADED = "DEGRADED";
    private static final String STATUS_DOWN = "DOWN";
    private static final String STATUS_UNREGISTERED = "UNREGISTERED";
    private static final String STATUS_UNKNOWN = "UNKNOWN";
    private static final String STATUS_OUT_OF_SERVICE = "OUT_OF_SERVICE";

    private static final String POOL_NORMAL = "NORMAL";
    private static final String POOL_WARN = "WARN";
    private static final String POOL_IDLE = "IDLE";

    private static final String LEVEL_WARN = "WARN";
    private static final String LEVEL_ERROR = "ERROR";

    private static final String ATTENTION_UNREGISTERED = "SERVICE_UNREGISTERED";
    private static final String ATTENTION_INSTANCE_DOWN = "INSTANCE_DOWN";
    private static final String ATTENTION_POOL_QUEUE = "POOL_QUEUE";
    private static final String ATTENTION_POOL_REJECTION = "POOL_REJECTION";
    private static final String ATTENTION_HEAP_HIGH = "HEAP_HIGH";

    private static final String TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    private static final double BYTES_PER_MB = 1024D * 1024D;
    private static final long MILLIS_PER_SECOND = 1000L;

    private static final Map<String, String> SERVICE_DISPLAY_NAMES = new LinkedHashMap<>();

    static {
        SERVICE_DISPLAY_NAMES.put("pmhub-gateway", "网关");
        SERVICE_DISPLAY_NAMES.put("pmhub-auth", "认证服务");
        SERVICE_DISPLAY_NAMES.put("pmhub-system", "系统管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-project", "项目管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-workflow", "审批流程");
        SERVICE_DISPLAY_NAMES.put("pmhub-monitor", "监控服务");
    }

    private final MonitorInstanceService instanceService;
    private final MonitorThreadPoolService threadPoolService;
    private final MonitorProperties properties;
    private final Executor aggregatorExecutor;

    /** 总览缓存 */
    private final AtomicReference<CachedDashboard> dashboardCache = new AtomicReference<>();

    /** 单服务详情缓存 */
    private final ConcurrentMap<String, CachedService> serviceCaches = new ConcurrentHashMap<>();

    /** 拒绝次数基线：instanceKey + beanName → 上次采样值 */
    private final ConcurrentMap<String, Long> rejectionBaseline = new ConcurrentHashMap<>();

    public DashboardService(MonitorInstanceService instanceService,
                            MonitorThreadPoolService threadPoolService,
                            MonitorProperties properties,
                            @Qualifier("monitorAggregatorExecutor") Executor aggregatorExecutor) {
        this.instanceService = instanceService;
        this.threadPoolService = threadPoolService;
        this.properties = properties;
        this.aggregatorExecutor = aggregatorExecutor;
    }

    /**
     * 总览页聚合数据，命中缓存直接返回。
     */
    public DashboardVO dashboard() {
        long now = System.currentTimeMillis();
        CachedDashboard cached = dashboardCache.get();
        if (cached != null && now < cached.expireAt()) {
            return cached.value();
        }
        DashboardVO vo = buildDashboard(now);
        dashboardCache.set(new CachedDashboard(now + cacheMillis(), vo));
        return vo;
    }

    /**
     * 单个服务详情；服务名必须在白名单内，否则抛出 {@link IllegalArgumentException}。
     */
    public ServiceMonitorVO serviceDetail(String serviceName) {
        validateServiceName(serviceName);
        long now = System.currentTimeMillis();
        CachedService cached = serviceCaches.get(serviceName);
        if (cached != null && now < cached.expireAt()) {
            return cached.value();
        }
        List<InstanceRef> refs = instanceService.refsByService(serviceName);
        ServiceMonitorVO vo = buildService(serviceName, refs);
        serviceCaches.put(serviceName, new CachedService(now + cacheMillis(), vo));
        return vo;
    }

    // ===== 总览组装 =====

    private DashboardVO buildDashboard(long now) {
        List<ServiceMonitorVO> services = buildAllServices();
        DashboardVO vo = new DashboardVO();
        vo.setGeneratedAt(formatTime(now));
        vo.setServices(services);
        vo.setKpi(buildKpi(services));
        vo.setPoolSummary(buildPoolSummary(services));
        vo.setAttention(buildAttention(services));
        return vo;
    }

    private List<ServiceMonitorVO> buildAllServices() {
        List<String> serviceNames = properties.getServiceWhitelist();
        Map<String, List<InstanceRef>> refsByService = new LinkedHashMap<>();
        List<InstanceRef> allRefs = new ArrayList<>();
        for (String serviceName : serviceNames) {
            List<InstanceRef> refs;
            try {
                refs = instanceService.refsByService(serviceName);
            } catch (Exception e) {
                log.warn("[monitor] 读取服务 {} 实例清单失败: {}", serviceName, e.getMessage());
                refs = Collections.emptyList();
            }
            refsByService.put(serviceName, refs);
            allRefs.addAll(refs);
        }

        Map<String, InstanceSnapshot> snapshots = collectInstances(allRefs);
        List<ServiceMonitorVO> services = new ArrayList<>();
        for (String serviceName : serviceNames) {
            services.add(assembleService(serviceName, refsByService.get(serviceName), snapshots));
        }
        return services;
    }

    private ServiceMonitorVO buildService(String serviceName, List<InstanceRef> refs) {
        Map<String, InstanceSnapshot> snapshots = collectInstances(refs);
        return assembleService(serviceName, refs, snapshots);
    }

    /**
     * 并行采集所有实例；单个实例超时或异常只降级该实例。
     */
    private Map<String, InstanceSnapshot> collectInstances(List<InstanceRef> refs) {
        Map<String, CompletableFuture<InstanceSnapshot>> futures = new LinkedHashMap<>();
        for (InstanceRef ref : refs) {
            futures.put(ref.instanceKey(), CompletableFuture.supplyAsync(() -> fetchInstance(ref), aggregatorExecutor));
        }

        Map<String, InstanceSnapshot> snapshots = new LinkedHashMap<>();
        for (InstanceRef ref : refs) {
            CompletableFuture<InstanceSnapshot> future = futures.get(ref.instanceKey());
            try {
                snapshots.put(ref.instanceKey(),
                        future.get(properties.getAggregateTimeoutMs(), TimeUnit.MILLISECONDS));
            } catch (Exception e) {
                log.warn("[monitor] 实例 {} 聚合失败: {}", ref.instanceKey(), e.getMessage());
                future.cancel(true);
                snapshots.put(ref.instanceKey(), fallbackSnapshot(ref, "监控数据暂不可用"));
            }
        }
        return snapshots;
    }

    private InstanceSnapshot fetchInstance(InstanceRef ref) {
        InstanceMonitorVO vo = new InstanceMonitorVO();
        vo.setInstanceKey(ref.instanceKey());
        vo.setHost(ref.host());
        vo.setPort(ref.port());
        vo.setStatus(STATUS_UNKNOWN);
        vo.setMessage("监控数据暂不可用");

        RuntimeDTO runtime;
        try {
            runtime = instanceService.runtime(ref);
        } catch (Exception e) {
            log.debug("[monitor] 实例 {} 运行态读取失败: {}", ref.instanceKey(), e.getMessage());
            return new InstanceSnapshot(vo, false);
        }
        if (runtime == null) {
            return new InstanceSnapshot(vo, false);
        }

        vo.setStatus(normalizeInstanceStatus(runtime.getHealthStatus()));
        vo.setMessage(runtime.getMessage());
        if (STATUS_UNKNOWN.equals(vo.getStatus()) && vo.getMessage() == null) {
            vo.setMessage("实例状态未知");
        }

        vo.setRunningSeconds(runtime.getRunningSeconds());
        vo.setSystemCpuUsage(runtime.getSystemCpuUsage());
        vo.setThreadLive(runtime.getThreadLive());
        vo.setThreadDaemon(runtime.getThreadDaemon());
        vo.setThreadPeak(runtime.getThreadPeak());
        vo.setHeapUsedBytes(runtime.getHeapUsedBytes());
        vo.setHeapMaxBytes(runtime.getHeapMaxBytes());
        vo.setHeapCommittedBytes(runtime.getHeapCommittedBytes());
        vo.setHeapUsagePercent(percent(runtime.getHeapUsedBytes(), runtime.getHeapMaxBytes()));
        vo.setNonHeapUsedBytes(runtime.getNonHeapUsedBytes());
        vo.setGcCount(runtime.getGcCount());
        vo.setGcPauseSeconds(runtime.getGcPauseSeconds());
        vo.setGcMaxPauseSeconds(runtime.getGcMaxPauseSeconds());
        vo.setGcLiveDataBytes(runtime.getGcLiveDataBytes());
        vo.setGcMaxDataBytes(runtime.getGcMaxDataBytes());

        boolean threadPoolSupported = false;
        if (STATUS_UP.equals(vo.getStatus())) {
            ThreadPoolInstanceVO poolVO;
            try {
                poolVO = threadPoolService.list(ref.instanceKey());
            } catch (Exception e) {
                log.debug("[monitor] 实例 {} 线程池读取失败: {}", ref.instanceKey(), e.getMessage());
                poolVO = null;
            }
            if (poolVO != null) {
                threadPoolSupported = poolVO.isSupported();
                if (poolVO.isAvailable() && poolVO.getList() != null) {
                    List<PoolMonitorVO> pools = new ArrayList<>();
                    for (ThreadPoolMetricVO metric : poolVO.getList()) {
                        pools.add(toPoolMonitor(ref, metric));
                    }
                    vo.setThreadPools(pools);
                }
            }
        }
        return new InstanceSnapshot(vo, threadPoolSupported);
    }

    private InstanceSnapshot fallbackSnapshot(InstanceRef ref, String message) {
        InstanceMonitorVO vo = new InstanceMonitorVO();
        vo.setInstanceKey(ref.instanceKey());
        vo.setHost(ref.host());
        vo.setPort(ref.port());
        vo.setStatus(STATUS_UNKNOWN);
        vo.setMessage(message);
        return new InstanceSnapshot(vo, false);
    }

    private PoolMonitorVO toPoolMonitor(InstanceRef ref, ThreadPoolMetricVO metric) {
        PoolMonitorVO pool = new PoolMonitorVO();
        BeanUtils.copyProperties(metric, pool);
        pool.setInstanceKey(ref.instanceKey());

        boolean growing = false;
        Long current = metric.getRejectionCount();
        if (current != null && metric.getBeanName() != null) {
            String baselineKey = ref.instanceKey() + ":" + metric.getBeanName();
            Long previous = rejectionBaseline.put(baselineKey, current);
            // 首次采样只建立基线，不判定为增长
            growing = previous != null && current > previous;
        }
        pool.setRejectionGrowing(growing);
        pool.setState(resolvePoolState(metric, growing));
        pool.setRejectionPolicyDesc(describePolicy(metric.getRejectionPolicyType()));
        return pool;
    }

    private String resolvePoolState(ThreadPoolMetricVO metric, boolean rejectionGrowing) {
        double queueThreshold = properties.getAlert() == null ? 80D : properties.getAlert().getQueueThreshold();
        if ((metric.getQueueUsagePercent() != null && metric.getQueueUsagePercent() >= queueThreshold)
                || rejectionGrowing) {
            return POOL_WARN;
        }
        if (isZero(metric.getTaskCount()) && isZero(metric.getActiveCount()) && isZero(metric.getQueueSize())) {
            return POOL_IDLE;
        }
        return POOL_NORMAL;
    }

    private ServiceMonitorVO assembleService(String serviceName, List<InstanceRef> refs,
                                             Map<String, InstanceSnapshot> snapshots) {
        ServiceMonitorVO service = new ServiceMonitorVO();
        service.setServiceName(serviceName);
        service.setDisplayName(displayName(serviceName));

        List<InstanceMonitorVO> instances = new ArrayList<>();
        List<PoolMonitorVO> allPools = new ArrayList<>();
        boolean threadPoolSupported = false;
        if (refs != null) {
            for (InstanceRef ref : refs) {
                InstanceSnapshot snapshot = snapshots.get(ref.instanceKey());
                if (snapshot == null) {
                    snapshot = fallbackSnapshot(ref, "监控数据暂不可用");
                }
                instances.add(snapshot.vo());
                threadPoolSupported = threadPoolSupported || snapshot.threadPoolSupported();
                if (snapshot.vo().getThreadPools() != null) {
                    allPools.addAll(snapshot.vo().getThreadPools());
                }
            }
        }

        service.setInstances(instances);
        service.setInstanceCount(instances.size());
        if (instances.isEmpty()) {
            service.setStatus(STATUS_UNREGISTERED);
            service.setThreadPoolSupported(false);
            return service;
        }

        service.setThreadPoolSupported(threadPoolSupported);
        service.setPools(allPools);
        service.setPoolCount(allPools.size());

        int poolWarnCount = 0;
        Double maxQueueUsage = null;
        for (PoolMonitorVO pool : allPools) {
            if (POOL_WARN.equals(pool.getState())) {
                poolWarnCount++;
            }
            if (pool.getQueueUsagePercent() != null
                    && (maxQueueUsage == null || pool.getQueueUsagePercent() > maxQueueUsage)) {
                maxQueueUsage = pool.getQueueUsagePercent();
            }
        }
        service.setPoolWarnCount(poolWarnCount);
        service.setPoolMaxQueueUsagePercent(maxQueueUsage);

        // 服务级字段取所有实例中的最差值
        service.setRunningSeconds(maxOf(instances, InstanceMonitorVO::getRunningSeconds));
        service.setSystemCpuUsage(maxOf(instances, InstanceMonitorVO::getSystemCpuUsage));
        service.setThreadLive(maxOf(instances, InstanceMonitorVO::getThreadLive));
        service.setThreadDaemon(maxOf(instances, InstanceMonitorVO::getThreadDaemon));
        service.setThreadPeak(maxOf(instances, InstanceMonitorVO::getThreadPeak));
        service.setHeapCommittedBytes(maxOf(instances, InstanceMonitorVO::getHeapCommittedBytes));
        service.setNonHeapUsedBytes(maxOf(instances, InstanceMonitorVO::getNonHeapUsedBytes));
        service.setGcCount(maxOf(instances, InstanceMonitorVO::getGcCount));
        service.setGcPauseSeconds(maxOf(instances, InstanceMonitorVO::getGcPauseSeconds));
        service.setGcMaxPauseSeconds(maxOf(instances, InstanceMonitorVO::getGcMaxPauseSeconds));
        service.setGcLiveDataBytes(maxOf(instances, InstanceMonitorVO::getGcLiveDataBytes));
        service.setGcMaxDataBytes(maxOf(instances, InstanceMonitorVO::getGcMaxDataBytes));
        fillWorstHeap(service, instances);

        boolean anyUp = false;
        boolean heapHigh = false;
        double heapThreshold = properties.getAlert() == null ? 85D : properties.getAlert().getHeapThreshold();
        for (InstanceMonitorVO instance : instances) {
            if (STATUS_UP.equals(instance.getStatus())) {
                anyUp = true;
            }
            if (instance.getHeapUsagePercent() != null && instance.getHeapUsagePercent() >= heapThreshold) {
                heapHigh = true;
            }
        }
        if (!anyUp) {
            service.setStatus(STATUS_DOWN);
        } else if (poolWarnCount > 0 || heapHigh) {
            service.setStatus(STATUS_DEGRADED);
        } else {
            service.setStatus(STATUS_UP);
        }
        return service;
    }

    private void fillWorstHeap(ServiceMonitorVO service, List<InstanceMonitorVO> instances) {
        InstanceMonitorVO worst = null;
        double worstPercent = -1D;
        for (InstanceMonitorVO instance : instances) {
            if (instance.getHeapUsagePercent() != null && instance.getHeapUsagePercent() > worstPercent) {
                worstPercent = instance.getHeapUsagePercent();
                worst = instance;
            }
        }
        if (worst != null) {
            service.setHeapUsedBytes(worst.getHeapUsedBytes());
            service.setHeapMaxBytes(worst.getHeapMaxBytes());
            service.setHeapCommittedBytes(worst.getHeapCommittedBytes());
            service.setHeapUsagePercent(worst.getHeapUsagePercent());
            return;
        }
        Long maxUsed = null;
        for (InstanceMonitorVO instance : instances) {
            if (instance.getHeapUsedBytes() != null
                    && (maxUsed == null || instance.getHeapUsedBytes() > maxUsed)) {
                maxUsed = instance.getHeapUsedBytes();
            }
        }
        service.setHeapUsedBytes(maxUsed);
        service.setHeapUsagePercent(null);
    }

    // ===== KPI / 分布 / 需关注 =====

    private DashboardKpiVO buildKpi(List<ServiceMonitorVO> services) {
        DashboardKpiVO kpi = new DashboardKpiVO();
        MaxHeapServiceVO maxHeap = null;
        for (ServiceMonitorVO service : services) {
            kpi.setServiceTotal(kpi.getServiceTotal() + 1);
            if (STATUS_UP.equals(service.getStatus()) || STATUS_DEGRADED.equals(service.getStatus())) {
                kpi.setServiceOnline(kpi.getServiceOnline() + 1);
            }
            for (InstanceMonitorVO instance : service.getInstances()) {
                kpi.setInstanceTotal(kpi.getInstanceTotal() + 1);
                if (STATUS_UP.equals(instance.getStatus())) {
                    kpi.setInstanceOnline(kpi.getInstanceOnline() + 1);
                }
            }
            for (PoolMonitorVO pool : service.getPools()) {
                kpi.setPoolTotal(kpi.getPoolTotal() + 1);
                if (POOL_WARN.equals(pool.getState())) {
                    kpi.setPoolWarn(kpi.getPoolWarn() + 1);
                } else if (POOL_IDLE.equals(pool.getState())) {
                    kpi.setPoolIdle(kpi.getPoolIdle() + 1);
                }
                if (pool.getRejectionCount() != null) {
                    kpi.setTotalRejections(kpi.getTotalRejections() + pool.getRejectionCount());
                }
            }
            if (service.getHeapUsagePercent() != null
                    && (maxHeap == null || service.getHeapUsagePercent() > maxHeap.getHeapUsagePercent())) {
                maxHeap = new MaxHeapServiceVO();
                maxHeap.setServiceName(service.getServiceName());
                maxHeap.setDisplayName(service.getDisplayName());
                maxHeap.setHeapUsagePercent(service.getHeapUsagePercent());
                maxHeap.setHeapUsedBytes(service.getHeapUsedBytes());
                maxHeap.setHeapMaxBytes(service.getHeapMaxBytes());
            }
        }
        kpi.setMaxHeapService(maxHeap);
        return kpi;
    }

    private PoolSummaryVO buildPoolSummary(List<ServiceMonitorVO> services) {
        PoolSummaryVO summary = new PoolSummaryVO();
        for (ServiceMonitorVO service : services) {
            for (PoolMonitorVO pool : service.getPools()) {
                summary.setTotal(summary.getTotal() + 1);
                if (POOL_WARN.equals(pool.getState())) {
                    summary.setWarn(summary.getWarn() + 1);
                } else if (POOL_IDLE.equals(pool.getState())) {
                    summary.setIdle(summary.getIdle() + 1);
                } else {
                    summary.setNormal(summary.getNormal() + 1);
                }
            }
        }
        return summary;
    }

    private List<AttentionItemVO> buildAttention(List<ServiceMonitorVO> services) {
        double queueThreshold = properties.getAlert() == null ? 80D : properties.getAlert().getQueueThreshold();
        double heapThreshold = properties.getAlert() == null ? 85D : properties.getAlert().getHeapThreshold();
        List<AttentionItemVO> items = new ArrayList<>();

        for (ServiceMonitorVO service : services) {
            if (STATUS_UNREGISTERED.equals(service.getStatus())) {
                items.add(attention(LEVEL_WARN, ATTENTION_UNREGISTERED, service,
                        null, null, null, "服务未在注册中心发现实例",
                        "请检查服务进程、Nacos 注册状态与网络连通性"));
                continue;
            }
            for (InstanceMonitorVO instance : service.getInstances()) {
                if (!STATUS_UP.equals(instance.getStatus())) {
                    String reason = instance.getMessage() == null ? "请检查实例进程与健康检查端点" : instance.getMessage();
                    items.add(attention(LEVEL_ERROR, ATTENTION_INSTANCE_DOWN, service,
                            instance.getInstanceKey(), null, null,
                            "实例不可用（状态：" + instance.getStatus() + "）", reason));
                }
                if (instance.getHeapUsagePercent() != null && instance.getHeapUsagePercent() >= heapThreshold) {
                    items.add(attention(LEVEL_WARN, ATTENTION_HEAP_HIGH, service,
                            instance.getInstanceKey(), null, null,
                            "堆使用率 " + percentText(instance.getHeapUsagePercent())
                                    + "（已用 " + mbText(instance.getHeapUsedBytes())
                                    + " / 上限 " + mbText(instance.getHeapMaxBytes()) + "）",
                            "堆内存接近上限，建议排查内存占用或调整堆参数"));
                }
            }
            for (PoolMonitorVO pool : service.getPools()) {
                String poolName = pool.getBusinessName() == null ? pool.getBeanName() : pool.getBusinessName();
                if (pool.getQueueUsagePercent() != null && pool.getQueueUsagePercent() >= queueThreshold) {
                    items.add(attention(LEVEL_WARN, ATTENTION_POOL_QUEUE, service,
                            pool.getInstanceKey(), pool.getBeanName(), poolName,
                            "队列水位 " + percentText(pool.getQueueUsagePercent())
                                    + "（" + pool.getQueueSize() + " / " + pool.getQueueCapacity() + "）",
                            "任务积压速度超过处理速度，建议检查该线程池负责的业务任务"));
                }
                if (pool.isRejectionGrowing()) {
                    items.add(attention(LEVEL_WARN, ATTENTION_POOL_REJECTION, service,
                            pool.getInstanceKey(), pool.getBeanName(), poolName,
                            "拒绝次数增长，当前累计 " + pool.getRejectionCount() + " 次",
                            "线程池已发生新增拒绝，建议检查队列容量、线程数与拒绝策略"));
                }
            }
        }
        items.sort(Comparator.comparingInt(item -> LEVEL_ERROR.equals(item.getLevel()) ? 0 : 1));
        return items;
    }

    private AttentionItemVO attention(String level, String type, ServiceMonitorVO service,
                                      String instanceKey, String poolBean, String poolBusinessName,
                                      String message, String detail) {
        AttentionItemVO item = new AttentionItemVO();
        item.setLevel(level);
        item.setType(type);
        item.setServiceName(service.getServiceName());
        item.setDisplayName(service.getDisplayName());
        item.setInstanceKey(instanceKey);
        item.setPoolBean(poolBean);
        item.setPoolBusinessName(poolBusinessName);
        item.setMessage(message);
        item.setDetail(detail);
        return item;
    }

    // ===== 工具方法 =====

    private void validateServiceName(String serviceName) {
        if (serviceName == null || serviceName.isBlank()
                || !properties.getServiceWhitelist().contains(serviceName)) {
            throw new IllegalArgumentException("服务不在监控白名单内: " + serviceName);
        }
    }

    private String normalizeInstanceStatus(String healthStatus) {
        if (STATUS_UP.equalsIgnoreCase(healthStatus)) {
            return STATUS_UP;
        }
        if (STATUS_DOWN.equalsIgnoreCase(healthStatus)) {
            return STATUS_DOWN;
        }
        if (STATUS_OUT_OF_SERVICE.equalsIgnoreCase(healthStatus)) {
            return STATUS_OUT_OF_SERVICE;
        }
        return STATUS_UNKNOWN;
    }

    private String displayName(String serviceName) {
        return SERVICE_DISPLAY_NAMES.getOrDefault(serviceName, serviceName);
    }

    private String describePolicy(String policyType) {
        if (policyType == null) {
            return null;
        }
        switch (policyType) {
            case "CALLER_RUNS":
                return "由提交线程执行";
            case "ABORT":
                return "抛异常";
            case "DISCARD":
                return "丢弃本次";
            case "DISCARD_OLDEST":
                return "丢弃最旧任务";
            case "CUSTOM":
                return "丢弃本次（自定义）";
            default:
                return null;
        }
    }

    private Double percent(Long used, Long max) {
        if (used == null || max == null || max <= 0) {
            return null;
        }
        return round1(Math.min(100.0, used * 100.0 / max));
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private boolean isZero(Number value) {
        return value != null && value.longValue() == 0L;
    }

    private long cacheMillis() {
        return Math.max(0, properties.getDashboardCacheSeconds()) * MILLIS_PER_SECOND;
    }

    private String formatTime(long millis) {
        return new SimpleDateFormat(TIME_PATTERN).format(new Date(millis));
    }

    private String percentText(Double value) {
        return String.format("%.1f%%", value);
    }

    private String mbText(Long bytes) {
        if (bytes == null) {
            return "未上报";
        }
        return String.format("%.0f MB", bytes / BYTES_PER_MB);
    }

    /** 取所有实例中某数值字段的最大值；全部为空时返回 null。 */
    private <T extends Comparable<T>> T maxOf(List<InstanceMonitorVO> instances,
                                               Function<InstanceMonitorVO, T> getter) {
        T max = null;
        for (InstanceMonitorVO instance : instances) {
            T value = getter.apply(instance);
            if (value != null && (max == null || value.compareTo(max) > 0)) {
                max = value;
            }
        }
        return max;
    }

    /** 单个实例的采集结果。 */
    private record InstanceSnapshot(InstanceMonitorVO vo, boolean threadPoolSupported) {
    }

    /** 总览缓存项。 */
    private record CachedDashboard(long expireAt, DashboardVO value) {
    }

    /** 单服务详情缓存项。 */
    private record CachedService(long expireAt, ServiceMonitorVO value) {
    }
}