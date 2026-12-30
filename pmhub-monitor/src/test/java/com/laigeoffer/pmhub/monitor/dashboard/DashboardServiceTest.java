package com.laigeoffer.pmhub.monitor.dashboard;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.dashboard.dto.AttentionItemVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.DashboardVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.PoolMonitorVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.ServiceMonitorVO;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import com.laigeoffer.pmhub.monitor.threadpools.MonitorThreadPoolService;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 监控总览聚合、状态派生、需关注项、缓存与拒绝增长基线测试。
 */
class DashboardServiceTest {

    private static final String WORKFLOW = "pmhub-workflow";
    private static final String PROJECT = "pmhub-project";
    private static final String WF_KEY = "pmhub-workflow-127.0.0.1:6808";

    private MonitorProperties properties;
    private MonitorInstanceService instanceService;
    private MonitorThreadPoolService threadPoolService;
    private DashboardService dashboardService;
    private InstanceRef workflowRef;

    @BeforeEach
    void setUp() {
        properties = new MonitorProperties();
        properties.setServiceWhitelist(new ArrayList<>(Arrays.asList(WORKFLOW, PROJECT)));

        instanceService = mock(MonitorInstanceService.class);
        threadPoolService = mock(MonitorThreadPoolService.class);
        Executor sameThread = Runnable::run;
        dashboardService = new DashboardService(instanceService, threadPoolService, properties, sameThread);

        workflowRef = new InstanceRef(WORKFLOW, WF_KEY, "127.0.0.1", 6808);
        when(instanceService.refsByService(WORKFLOW)).thenReturn(Collections.singletonList(workflowRef));
        when(instanceService.refsByService(PROJECT)).thenReturn(Collections.emptyList());
        when(instanceService.runtime(workflowRef)).thenReturn(runtime(33D, 33L, 100L, 8.2D));
        when(threadPoolService.list(WF_KEY)).thenReturn(ThreadPoolInstanceVO.ok(Collections.emptyList()));
    }

    @Test
    @DisplayName("未注册服务保留占位并生成 SERVICE_UNREGISTERED，KPI 统计正确")
    void shouldKeepUnregisteredServicePlaceholder() {
        when(threadPoolService.list(WF_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(pool(10L, 0, 0, null))));

        DashboardVO dashboard = dashboardService.dashboard();

        assertEquals(2, dashboard.getServices().size());
        ServiceMonitorVO workflow = dashboard.getServices().get(0);
        ServiceMonitorVO project = dashboard.getServices().get(1);
        assertEquals(WORKFLOW, workflow.getServiceName());
        assertEquals("审批流程", workflow.getDisplayName());
        assertEquals("UP", workflow.getStatus());
        assertEquals("UNREGISTERED", project.getStatus());
        assertEquals(0, project.getInstanceCount());
        assertFalse(project.isThreadPoolSupported());

        assertTrue(hasAttention(dashboard, "SERVICE_UNREGISTERED"));
        assertEquals(2, dashboard.getKpi().getServiceTotal());
        assertEquals(1, dashboard.getKpi().getServiceOnline());
        assertEquals(1, dashboard.getKpi().getInstanceTotal());
        assertEquals(1, dashboard.getKpi().getInstanceOnline());
        assertEquals(1, dashboard.getKpi().getPoolTotal());
    }

    @Test
    @DisplayName("队列水位达到阈值：池 WARN、服务 DEGRADED、生成 POOL_QUEUE，默认配置 IDLE 判定正确")
    void shouldMarkPoolWarnAndServiceDegraded() {
        when(threadPoolService.list(WF_KEY)).thenReturn(ThreadPoolInstanceVO.ok(
                Collections.singletonList(pool(100L, 2, 82, 82D))));

        DashboardVO dashboard = dashboardService.dashboard();

        ServiceMonitorVO workflow = dashboard.getServices().get(0);
        PoolMonitorVO pool = workflow.getPools().get(0);
        assertEquals("WARN", pool.getState());
        assertEquals(WF_KEY, pool.getInstanceKey());
        assertEquals("DEGRADED", workflow.getStatus());
        assertEquals(1, workflow.getPoolWarnCount());
        assertEquals(1, dashboard.getPoolSummary().getWarn());
        assertEquals(1, dashboard.getKpi().getPoolWarn());
        assertTrue(hasAttention(dashboard, "POOL_QUEUE"));
        assertEquals("由提交线程执行", pool.getRejectionPolicyDesc());
    }

    @Test
    @DisplayName("空闲池判定：无任务、无活跃线程、无排队为 IDLE")
    void shouldMarkIdlePool() {
        when(threadPoolService.list(WF_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(pool(0L, 0, 0, 0D))));

        DashboardVO dashboard = dashboardService.dashboard();

        assertEquals("IDLE", dashboard.getServices().get(0).getPools().get(0).getState());
        assertEquals("UP", dashboard.getServices().get(0).getStatus());
        assertEquals(1, dashboard.getPoolSummary().getIdle());
    }

    @Test
    @DisplayName("堆使用率达到阈值：服务 DEGRADED、生成 HEAP_HIGH、KPI 给出最高堆服务")
    void shouldMarkHeapHighAndDegraded() {
        when(instanceService.runtime(workflowRef)).thenReturn(runtime(90D, 900L, 1000L, 8.2D));

        DashboardVO dashboard = dashboardService.dashboard();

        assertEquals("DEGRADED", dashboard.getServices().get(0).getStatus());
        assertTrue(hasAttention(dashboard, "HEAP_HIGH"));
        assertNotNull(dashboard.getKpi().getMaxHeapService());
        assertEquals(WORKFLOW, dashboard.getKpi().getMaxHeapService().getServiceName());
        assertEquals(90D, dashboard.getKpi().getMaxHeapService().getHeapUsagePercent());
    }

    @Test
    @DisplayName("拒绝增长：首轮只建基线不告警，后续增长标记 WARN 并生成 POOL_REJECTION")
    void shouldTrackRejectionBaselineInMemory() {
        properties.setDashboardCacheSeconds(0);
        ThreadPoolMetricVO metric = pool(100L, 0, 0, 0D);
        metric.setRejectionCount(0L);
        when(threadPoolService.list(WF_KEY)).thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(metric)));

        DashboardVO first = dashboardService.dashboard();
        assertFalse(first.getServices().get(0).getPools().get(0).isRejectionGrowing());
        assertEquals("NORMAL", first.getServices().get(0).getPools().get(0).getState());
        assertFalse(hasAttention(first, "POOL_REJECTION"));

        metric.setRejectionCount(3L);
        DashboardVO second = dashboardService.dashboard();
        PoolMonitorVO pool = second.getServices().get(0).getPools().get(0);
        assertTrue(pool.isRejectionGrowing());
        assertEquals("WARN", pool.getState());
        assertEquals("DEGRADED", second.getServices().get(0).getStatus());
        assertTrue(hasAttention(second, "POOL_REJECTION"));
    }

    @Test
    @DisplayName("缓存命中不重复采集，缓存秒数为 0 时每次重新采集")
    void shouldUseDashboardCache() {
        dashboardService.dashboard();
        dashboardService.dashboard();
        verify(instanceService, times(1)).runtime(workflowRef);

        DashboardService noCacheService = new DashboardService(
                instanceService, threadPoolService, properties, Runnable::run);
        properties.setDashboardCacheSeconds(0);
        noCacheService.dashboard();
        noCacheService.dashboard();
        verify(instanceService, times(3)).runtime(workflowRef);
    }

    @Test
    @DisplayName("实例运行态异常：实例降级 UNKNOWN、服务 DOWN、ERROR 项排在 WARN 前")
    void shouldDegradeInstanceAndSortAttentionByLevel() {
        when(instanceService.runtime(workflowRef)).thenThrow(new RuntimeException("read timeout"));

        DashboardVO dashboard = dashboardService.dashboard();

        ServiceMonitorVO workflow = dashboard.getServices().get(0);
        assertEquals("DOWN", workflow.getStatus());
        assertEquals("UNKNOWN", workflow.getInstances().get(0).getStatus());
        assertEquals("ERROR", dashboard.getAttention().get(0).getLevel());
        assertEquals("INSTANCE_DOWN", dashboard.getAttention().get(0).getType());
        assertTrue(hasAttention(dashboard, "SERVICE_UNREGISTERED"));
    }

    @Test
    @DisplayName("多实例：服务级字段取最差值，实例明细完整保留")
    void shouldAggregateWorstValuesForMultipleInstances() {
        InstanceRef secondRef = new InstanceRef(WORKFLOW, "pmhub-workflow-127.0.0.1:6809", "127.0.0.1", 6809);
        when(instanceService.refsByService(WORKFLOW)).thenReturn(Arrays.asList(workflowRef, secondRef));
        when(instanceService.runtime(secondRef)).thenReturn(runtime(70D, 700L, 1000L, 40D));
        when(threadPoolService.list("pmhub-workflow-127.0.0.1:6809"))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.emptyList()));

        DashboardVO dashboard = dashboardService.dashboard();

        ServiceMonitorVO workflow = dashboard.getServices().get(0);
        assertEquals(2, workflow.getInstanceCount());
        assertEquals(2, workflow.getInstances().size());
        assertEquals(70D, workflow.getHeapUsagePercent());
        assertEquals(40D, workflow.getSystemCpuUsage());
        assertEquals(2, dashboard.getKpi().getInstanceTotal());
    }

    @Test
    @DisplayName("服务详情：白名单内正常返回；白名单外抛 IllegalArgumentException")
    void shouldReturnServiceDetailAndRejectUnknownService() {
        ServiceMonitorVO detail = dashboardService.serviceDetail(WORKFLOW);
        assertEquals(WORKFLOW, detail.getServiceName());
        assertEquals("审批流程", detail.getDisplayName());
        assertEquals("UP", detail.getStatus());

        ServiceMonitorVO project = dashboardService.serviceDetail(PROJECT);
        assertEquals("UNREGISTERED", project.getStatus());

        assertThrows(IllegalArgumentException.class, () -> dashboardService.serviceDetail("not-exist"));
        assertThrows(IllegalArgumentException.class, () -> dashboardService.serviceDetail(null));
    }

    @Test
    @DisplayName("线程池未接入的服务：supported=false 且不报线程池异常")
    void shouldMarkThreadPoolUnsupported() {
        when(instanceService.runtime(workflowRef)).thenReturn(runtime(20D, 20L, 100L, 1D));
        when(threadPoolService.list(anyString())).thenReturn(ThreadPoolInstanceVO.unsupported());

        DashboardVO dashboard = dashboardService.dashboard();

        ServiceMonitorVO workflow = dashboard.getServices().get(0);
        assertFalse(workflow.isThreadPoolSupported());
        assertEquals(0, workflow.getPoolCount());
    }

    private boolean hasAttention(DashboardVO dashboard, String type) {
        List<AttentionItemVO> items = dashboard.getAttention();
        if (items == null) {
            return false;
        }
        return items.stream().anyMatch(item -> type.equals(item.getType()));
    }

    /** 构造运行态：堆百分比由 used/max 计算，systemCpu 直接透传。 */
    private RuntimeDTO runtime(double heapPercent, long heapUsed, long heapMax, double cpu) {
        RuntimeDTO dto = new RuntimeDTO();
        dto.setStatus("up");
        dto.setHealthStatus("UP");
        dto.setSystemCpuUsage(cpu);
        dto.setThreadLive(68);
        dto.setHeapUsedBytes(heapUsed);
        dto.setHeapMaxBytes(heapMax);
        dto.setHeapCommittedBytes(heapUsed);
        dto.setGcCount(21L);
        dto.setGcPauseSeconds(0.74D);
        dto.setGcMaxPauseSeconds(0.08D);
        dto.setGcLiveDataBytes(heapUsed);
        dto.setGcMaxDataBytes(heapMax);
        return dto;
    }

    /** 构造一个有界线程池指标。 */
    private ThreadPoolMetricVO pool(long taskCount, int activeCount, int queueSize, Double queueUsagePercent) {
        ThreadPoolMetricVO metric = new ThreadPoolMetricVO();
        metric.setBeanName("workflowIoExecutor");
        metric.setBusinessName("文件导入导出");
        metric.setPoolType("COMMON");
        metric.setCoreSize(1);
        metric.setMaxSize(2);
        metric.setActiveCount(activeCount);
        metric.setPoolSize(1);
        metric.setQueueSize(queueSize);
        metric.setQueueCapacity(100);
        metric.setQueueUsagePercent(queueUsagePercent);
        metric.setTaskCount(taskCount);
        metric.setCompletedTaskCount(taskCount);
        metric.setRejectionCount(0L);
        metric.setRejectionPolicyType("CALLER_RUNS");
        return metric;
    }
}