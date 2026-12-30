package com.laigeoffer.pmhub.monitor.alert;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertDispatcher;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import com.laigeoffer.pmhub.monitor.threadpools.MonitorThreadPoolService;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 监控告警规则与生命周期测试：四条规则触发/恢复、连续次数、队列级别、拒绝基线、
 * 离线接管、重启去重、采集失败不误恢复。
 */
class MonitorAlertServiceTest {

    private static final String SERVICE = "pmhub-system";
    private static final String INSTANCE_KEY = "pmhub-system-127.0.0.1:6801";
    private static final String BEAN_NAME = "taskCenterExecutor";

    private MonitorProperties properties;
    private MonitorInstanceService instanceService;
    private MonitorThreadPoolService threadPoolService;
    private MonitorAlertRecordMapper recordMapper;
    private AlertDispatcher alertDispatcher;
    private MonitorAlertService alertService;
    private InstanceRef ref;
    private final List<MonitorAlertRecord> store = new ArrayList<>();
    private final AtomicLong idGenerator = new AtomicLong(100L);

    @BeforeEach
    void setUp() {
        properties = new MonitorProperties();
        properties.setServiceWhitelist(Collections.singletonList(SERVICE));
        properties.getAlert().setEnabled(true);
        properties.getAlert().setHeapConsecutiveTimes(2);
        properties.getAlert().setHeapThreshold(85D);
        properties.getAlert().setQueueThreshold(80D);
        properties.getAlert().setRejectionQuietMinutes(5);

        ref = new InstanceRef(SERVICE, INSTANCE_KEY, "127.0.0.1", 6801);
        instanceService = org.mockito.Mockito.mock(MonitorInstanceService.class);
        threadPoolService = org.mockito.Mockito.mock(MonitorThreadPoolService.class);
        recordMapper = org.mockito.Mockito.mock(MonitorAlertRecordMapper.class);
        alertDispatcher = org.mockito.Mockito.mock(AlertDispatcher.class);
        alertService = new MonitorAlertService(properties, instanceService, threadPoolService,
                recordMapper, alertDispatcher);

        when(instanceService.refsByService(SERVICE)).thenReturn(Collections.singletonList(ref));
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 10L, 100L));
        when(threadPoolService.list(INSTANCE_KEY)).thenReturn(ThreadPoolInstanceVO.unavailable("未接入"));
        when(recordMapper.selectActiveList()).thenAnswer(invocation -> activeSnapshot());
        when(recordMapper.insert(any(MonitorAlertRecord.class))).thenAnswer(invocation -> {
            MonitorAlertRecord record = invocation.getArgument(0);
            if (record.getId() == null) {
                record.setId(idGenerator.incrementAndGet());
            }
            store.add(record);
            return 1;
        });
        when(recordMapper.updateById(any(MonitorAlertRecord.class))).thenReturn(1);
        when(recordMapper.markRecovered(anyLong(), any(Date.class), anyLong(), any(Date.class))).thenReturn(1);
    }

    @Test
    @DisplayName("堆使用率连续两轮达到阈值才创建，回落自动恢复，再次命中生成新记录")
    void shouldCreateHeapAlertAfterConsecutiveHitsAndRecover() {
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));

        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        verify(alertDispatcher, never()).dispatchNew(any());

        alertService.evaluate();
        List<MonitorAlertRecord> active = activeSnapshot();
        assertEquals(1, active.size());
        MonitorAlertRecord heap = active.get(0);
        assertEquals("heap:" + SERVICE + ":" + INSTANCE_KEY, heap.getAlertKey());
        assertEquals(heap.getAlertKey(), heap.getActiveKey());
        assertEquals("ATTENTION", heap.getLevel());
        assertEquals("ATTENTION", heap.getTriggerLevel());
        assertEquals("HEAP", heap.getSourceType());
        assertEquals("heap-high", heap.getMetricCode());
        assertEquals("90.0%", heap.getCurrentValue());
        assertEquals("85%", heap.getThresholdValue());
        assertEquals("UNACKNOWLEDGED", heap.getHandleStatus());
        assertNotNull(heap.getTriggeredAt());
        verify(alertDispatcher, times(1)).dispatchNew(heap);

        // 活动期间继续命中只刷新，不重复创建
        alertService.evaluate();
        assertEquals(1, activeSnapshot().size());
        verify(recordMapper, times(1)).insert(any(MonitorAlertRecord.class));
        verify(alertDispatcher, times(1)).dispatchOngoing(heap);

        // 使用率回落后自动恢复，activeKey 置空
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 20L, 100L));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        assertEquals("RECOVERED", heap.getStatus());
        assertEquals("RECOVERED", heap.getHandleStatus());
        assertNull(heap.getActiveKey());
        assertNotNull(heap.getRecoveredAt());
        assertNotNull(heap.getDurationSeconds());
        // 恢复必须走专用 SQL 显式置空 active_key，否则历史记录会占用唯一键导致下次无法触发
        verify(recordMapper, times(1)).markRecovered(eq(heap.getId()), any(Date.class), anyLong(), any(Date.class));

        // 恢复后再次连续两轮命中，生成新的历史记录
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();
        assertEquals(0, activeSnapshot().size());
        alertService.evaluate();
        assertEquals(1, activeSnapshot().size());
        assertEquals(2, store.size());
        verify(recordMapper, times(2)).insert(any(MonitorAlertRecord.class));
    }

    @Test
    @DisplayName("连续命中中间回落会清零计数，需要重新连续两轮")
    void shouldResetConsecutiveHitsWhenConditionDisappears() {
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 20L, 100L));
        alertService.evaluate();
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();

        assertTrue(activeSnapshot().isEmpty());
        verify(recordMapper, never()).insert(any(MonitorAlertRecord.class));
    }

    @Test
    @DisplayName("实例采集失败连续两轮创建离线告警，恢复健康后自动关闭")
    void shouldCreateOfflineAlertAfterTwoRoundsAndRecover() {
        when(instanceService.runtime(ref)).thenReturn(runtime("unknown", null, null));

        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        alertService.evaluate();

        List<MonitorAlertRecord> active = activeSnapshot();
        assertEquals(1, active.size());
        MonitorAlertRecord offline = active.get(0);
        assertEquals("instance-offline:" + SERVICE + ":" + INSTANCE_KEY, offline.getAlertKey());
        assertEquals("URGENT", offline.getLevel());
        assertEquals("SERVICE", offline.getSourceType());
        assertEquals(INSTANCE_KEY, offline.getTargetName());
        assertEquals("健康状态未知（连接失败）", offline.getCurrentValue());

        when(instanceService.runtime(ref)).thenReturn(runtime("up", 10L, 100L));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        assertEquals("RECOVERED", offline.getStatus());
        assertNull(offline.getActiveKey());
    }

    @Test
    @DisplayName("服务无实例时使用服务级离线 key，重新注册后自动恢复")
    void shouldUseServiceLevelKeyWhenNoInstances() {
        when(instanceService.refsByService(SERVICE)).thenReturn(Collections.emptyList());

        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        alertService.evaluate();

        assertEquals(1, activeSnapshot().size());
        MonitorAlertRecord offline = activeSnapshot().get(0);
        assertEquals("instance-offline:" + SERVICE + ":__service__", offline.getAlertKey());
        assertEquals("服务未注册", offline.getTargetName());
        assertEquals("URGENT", offline.getLevel());

        when(instanceService.refsByService(SERVICE)).thenReturn(Collections.singletonList(ref));
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 10L, 100L));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        assertEquals("RECOVERED", offline.getStatus());
    }

    @Test
    @DisplayName("实例确认 DOWN 时由离线告警接管，自动关闭该实例堆与线程池活动告警")
    void shouldRecoverHeapAndPoolAlertsWhenInstanceConfirmedDown() {
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        ThreadPoolMetricVO pool = pool(50, 50, 50, 100D, null);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(pool)));

        alertService.evaluate();
        alertService.evaluate();
        assertEquals(2, activeSnapshot().size());

        when(instanceService.runtime(ref)).thenReturn(runtime("down", null, null));
        alertService.evaluate();
        // 第一轮 DOWN：堆和队列告警被关闭；离线连续一轮尚未达到 2 轮
        assertEquals(0, activeSnapshot().size());
        long recoveredCount = store.stream().filter(r -> "RECOVERED".equals(r.getStatus())).count();
        assertEquals(2, recoveredCount);

        alertService.evaluate();
        List<MonitorAlertRecord> active = activeSnapshot();
        assertEquals(1, active.size());
        assertEquals("instance-offline:" + SERVICE + ":" + INSTANCE_KEY, active.get(0).getAlertKey());
        assertEquals("URGENT", active.get(0).getLevel());
    }

    @Test
    @DisplayName("采集状态未知时保持已有堆告警不误恢复，且不评估线程池")
    void shouldKeepHeapAlertWhenCollectionFails() {
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();
        alertService.evaluate();
        MonitorAlertRecord heap = activeSnapshot().get(0);

        when(instanceService.runtime(ref)).thenReturn(runtime("unknown", null, null));
        org.mockito.Mockito.clearInvocations(threadPoolService);
        alertService.evaluate();

        assertTrue(activeSnapshot().contains(heap));
        assertEquals("ACTIVE", heap.getStatus());
        assertEquals("UNACKNOWLEDGED", heap.getHandleStatus());
        verify(threadPoolService, never()).list(INSTANCE_KEY);
    }

    @Test
    @DisplayName("健康实例堆指标缺失时跳过评估，已有堆告警保持活动")
    void shouldKeepHeapAlertWhenHeapMetricMissing() {
        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();
        alertService.evaluate();
        MonitorAlertRecord heap = activeSnapshot().get(0);

        when(instanceService.runtime(ref)).thenReturn(runtime("up", null, null));
        alertService.evaluate();

        assertEquals(1, activeSnapshot().size());
        assertEquals("ACTIVE", heap.getStatus());
        verify(alertDispatcher, never()).dispatchOngoing(heap);
    }

    @Test
    @DisplayName("队列水位 85% 首轮创建关注告警，升到 100% 同一条记录升为紧急，恢复后关闭")
    void shouldCreateQueueAlertImmediatelyAndEscalate() {
        ThreadPoolMetricVO pool = pool(17, 20, 3, 85D, null);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(pool)));

        alertService.evaluate();
        List<MonitorAlertRecord> active = activeSnapshot();
        assertEquals(1, active.size());
        MonitorAlertRecord queue = active.get(0);
        assertEquals("pool-queue:" + SERVICE + ":" + INSTANCE_KEY + ":" + BEAN_NAME, queue.getAlertKey());
        assertEquals("ATTENTION", queue.getLevel());
        assertEquals("ATTENTION", queue.getTriggerLevel());
        assertEquals("任务中心聚合（" + BEAN_NAME + "）", queue.getTargetName());
        assertEquals("85%（17 / 20）", queue.getCurrentValue());
        assertEquals("80%", queue.getThresholdValue());
        assertEquals("UNACKNOWLEDGED", queue.getHandleStatus());

        // 水位升到 100%：同一条记录升级为 URGENT，首次触发级别保持 ATTENTION
        ThreadPoolMetricVO high = pool(50, 50, 0, 100D, null);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(high)));
        alertService.evaluate();

        assertEquals(1, activeSnapshot().size());
        assertTrue(store.size() == 1);
        assertEquals("URGENT", queue.getLevel());
        assertEquals("ATTENTION", queue.getTriggerLevel());
        assertEquals("100%（50 / 50）", queue.getCurrentValue());
        verify(alertDispatcher, times(1)).dispatchOngoing(queue);

        // 水位回落到 40%：自动恢复
        ThreadPoolMetricVO low = pool(20, 50, 30, 40D, null);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(low)));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        assertEquals("RECOVERED", queue.getStatus());
        assertEquals("RECOVERED", queue.getHandleStatus());
    }

    @Test
    @DisplayName("拒绝次数首轮只建基线，增长才告警，5 分钟无新增自动恢复，再增长生成新记录")
    void shouldAlertRejectionGrowthAfterBaselineAndRecoverAfterQuietPeriod() {
        ThreadPoolMetricVO baseline = pool(10, 50, 40, 20D, 0L);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(baseline)));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());

        // 拒绝次数增长：创建 ATTENTION 活动告警
        ThreadPoolMetricVO grew = pool(10, 50, 40, 20D, 5L);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(grew)));
        alertService.evaluate();

        assertEquals(1, activeSnapshot().size());
        MonitorAlertRecord rejection = activeSnapshot().get(0);
        assertEquals("pool-rejection:" + SERVICE + ":" + INSTANCE_KEY + ":" + BEAN_NAME, rejection.getAlertKey());
        assertEquals("ATTENTION", rejection.getLevel());
        assertEquals("累计 5 次（较上轮增加 5 次）", rejection.getCurrentValue());
        Date firstLastSeen = rejection.getLastSeenAt();

        // 无新增且在静默期内：保持活动不刷新 last_seen_at
        alertService.evaluate();
        assertEquals(1, activeSnapshot().size());
        assertEquals(firstLastSeen, rejection.getLastSeenAt());
        assertEquals("ACTIVE", rejection.getStatus());

        // 模拟超过 5 分钟无新增：自动恢复
        rejection.setLastSeenAt(new Date(System.currentTimeMillis() - 6 * 60 * 1000L));
        alertService.evaluate();
        assertTrue(activeSnapshot().isEmpty());
        assertEquals("RECOVERED", rejection.getStatus());
        assertEquals("RECOVERED", rejection.getHandleStatus());
        assertNotNull(rejection.getDurationSeconds());
        assertTrue(rejection.getDurationSeconds() >= 0L);

        // 恢复后拒绝次数再次增长：生成新记录
        ThreadPoolMetricVO grewAgain = pool(10, 50, 40, 20D, 9L);
        when(threadPoolService.list(INSTANCE_KEY))
                .thenReturn(ThreadPoolInstanceVO.ok(Collections.singletonList(grewAgain)));
        alertService.evaluate();
        assertEquals(1, activeSnapshot().size());
        assertEquals(2, store.size());
        assertEquals("累计 9 次（较上轮增加 4 次）", activeSnapshot().get(0).getCurrentValue());
    }

    @Test
    @DisplayName("已有持久化活动告警时重启不会重复创建，首轮也会维持原记录")
    void shouldNotRecreatePersistedActiveAlertAfterRestart() {
        MonitorAlertRecord persisted = new MonitorAlertRecord();
        persisted.setId(9L);
        persisted.setAlertKey("heap:" + SERVICE + ":" + INSTANCE_KEY);
        persisted.setActiveKey(persisted.getAlertKey());
        persisted.setLevel("ATTENTION");
        persisted.setTriggerLevel("ATTENTION");
        persisted.setSourceType("HEAP");
        persisted.setMetricCode("heap-high");
        persisted.setMetricName("堆内存使用率过高");
        persisted.setServiceName(SERVICE);
        persisted.setServiceLabel("系统管理");
        persisted.setInstanceKey(INSTANCE_KEY);
        persisted.setTargetName(INSTANCE_KEY);
        persisted.setCurrentValue("88.0%");
        persisted.setThresholdValue("85%");
        persisted.setStatus("ACTIVE");
        persisted.setHandleStatus("UNACKNOWLEDGED");
        persisted.setTriggeredAt(new Date(System.currentTimeMillis() - 10 * 60 * 1000L));
        persisted.setLastSeenAt(new Date(System.currentTimeMillis() - 30 * 1000L));
        store.add(persisted);

        when(instanceService.runtime(ref)).thenReturn(runtime("up", 90L, 100L));
        alertService.evaluate();

        assertEquals(1, activeSnapshot().size());
        assertEquals(9L, activeSnapshot().get(0).getId());
        assertEquals("90.0%", activeSnapshot().get(0).getCurrentValue());
        verify(recordMapper, never()).insert(any(MonitorAlertRecord.class));
        verify(alertDispatcher).dispatchOngoing(persisted);
        verify(alertDispatcher, never()).dispatchNew(any());
    }

    @Test
    @DisplayName("总开关关闭时不评估、不建新告警、不发通知")
    void shouldSkipEvaluationWhenDisabled() {
        properties.getAlert().setEnabled(false);

        alertService.evaluate();

        verify(instanceService, never()).refsByService(any());
        verify(recordMapper, never()).insert(any(MonitorAlertRecord.class));
        verify(alertDispatcher, never()).dispatchNew(any());
        assertEquals("告警评估已关闭", alertService.lastEvaluationMessage());
    }

    @Test
    @DisplayName("实例从注册清单移除时，旧实例离线/指标告警自动恢复")
    void shouldRecoverAlertsForInstanceRemovedFromRegistry() {
        when(instanceService.runtime(ref)).thenReturn(runtime("unknown", null, null));
        alertService.evaluate();
        alertService.evaluate();
        assertEquals(1, activeSnapshot().size());
        MonitorAlertRecord offline = activeSnapshot().get(0);

        InstanceRef other = new InstanceRef(SERVICE, "pmhub-system-127.0.0.1:6802", "127.0.0.1", 6802);
        when(instanceService.refsByService(SERVICE)).thenReturn(Collections.singletonList(other));
        when(instanceService.runtime(other)).thenReturn(runtime("up", 10L, 100L));
        when(threadPoolService.list(other.instanceKey())).thenReturn(ThreadPoolInstanceVO.unavailable("未接入"));

        alertService.evaluate();

        assertEquals("RECOVERED", offline.getStatus());
        assertNull(offline.getActiveKey());
        assertTrue(activeSnapshot().isEmpty());
    }

    private List<MonitorAlertRecord> activeSnapshot() {
        List<MonitorAlertRecord> list = new ArrayList<>();
        for (MonitorAlertRecord record : store) {
            if ("ACTIVE".equals(record.getStatus()) && record.getActiveKey() != null) {
                list.add(record);
            }
        }
        return list;
    }

    private RuntimeDTO runtime(String status, Long heapUsed, Long heapMax) {
        RuntimeDTO dto = new RuntimeDTO();
        dto.setStatus(status);
        dto.setHeapUsedBytes(heapUsed);
        dto.setHeapMaxBytes(heapMax);
        return dto;
    }

    private ThreadPoolMetricVO pool(Integer queueSize, Integer queueCapacity, Integer remaining,
                                    Double usagePercent, Long rejectionCount) {
        ThreadPoolMetricVO pool = new ThreadPoolMetricVO();
        pool.setBeanName(BEAN_NAME);
        pool.setBusinessName("任务中心聚合");
        pool.setQueueSize(queueSize);
        pool.setQueueCapacity(queueCapacity);
        pool.setQueueRemainingCapacity(remaining);
        pool.setQueueUsagePercent(usagePercent);
        pool.setRejectionCount(rejectionCount);
        return pool;
    }
}