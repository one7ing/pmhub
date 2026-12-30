package com.laigeoffer.pmhub.monitor.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertChannel;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertChannelRegistry;
import com.laigeoffer.pmhub.monitor.alert.channel.WeComAlertChannel;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertNotifyRecord;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertDetailVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertHistoryVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertOverviewVO;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警看板查询与处理服务测试：总览分桶/分布/热力/恢复、历史筛选分页、详情与处理状态机。
 */
class MonitorAlertQueryServiceTest {

    private MonitorAlertRecordMapper recordMapper;
    private MonitorAlertNotifyRecordMapper notifyMapper;
    private AlertChannelRegistry channelRegistry;
    private MonitorProperties properties;
    private AlertChannel emailChannel;
    private AlertChannel wecomChannel;
    private MonitorAlertQueryService service;

    @BeforeEach
    void setUp() {
        recordMapper = mock(MonitorAlertRecordMapper.class);
        notifyMapper = mock(MonitorAlertNotifyRecordMapper.class);
        channelRegistry = mock(AlertChannelRegistry.class);
        properties = new MonitorProperties();
        properties.getAlert().setEnabled(true);
        properties.getAlert().setChannels(Arrays.asList("email", "WECOM", "EMAIL"));
        properties.getAlert().setHeapThreshold(85D);
        properties.getAlert().setHeapConsecutiveTimes(2);
        properties.getAlert().setQueueThreshold(80D);

        emailChannel = mock(AlertChannel.class);
        when(emailChannel.code()).thenReturn("EMAIL");
        when(emailChannel.displayName()).thenReturn("邮件通知");
        when(emailChannel.isConfigured()).thenReturn(true);
        wecomChannel = mock(AlertChannel.class);
        when(wecomChannel.code()).thenReturn("WECOM");
        when(wecomChannel.displayName()).thenReturn("企业微信通知");
        when(wecomChannel.isConfigured()).thenReturn(false);
        when(channelRegistry.get("EMAIL")).thenReturn(emailChannel);
        when(channelRegistry.get("WECOM")).thenReturn(wecomChannel);
        when(channelRegistry.all()).thenReturn(Arrays.asList(wecomChannel, emailChannel));

        service = new MonitorAlertQueryService(recordMapper, notifyMapper, channelRegistry, properties);
    }

    @Test
    @DisplayName("总览按 12 个 2 小时桶对齐统计，空维度返回空列表且不报错")
    void shouldBuildEmptyOverviewBuckets() {
        when(recordMapper.selectActiveSummary()).thenReturn(Collections.emptyMap());
        when(notifyMapper.selectLatestPerChannel()).thenReturn(Collections.emptyList());
        when(recordMapper.selectActiveList()).thenReturn(Collections.emptyList());

        AlertOverviewVO overview = service.overview();

        assertNotNull(overview.getGeneratedAt());
        assertTrue(overview.getMeta().isAlertEnabled());
        assertEquals(4, overview.getMeta().getRuleCount());
        assertEquals(4, overview.getMeta().getRules().size());
        assertEquals(12, overview.getTrend24h().size());
        assertEquals("现在", overview.getTrend24h().get(11).getLabel());
        int firstHour = LocalDateTime.parse(overview.getTrend24h().get(0).getBucketStart(),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")).getHour();
        assertEquals(firstHour + "时", overview.getTrend24h().get(0).getLabel());
        assertTrue(overview.getServiceDistribution().isEmpty());
        assertTrue(overview.getHeatmap().isEmpty());
        assertTrue(overview.getTimeline().isEmpty());
        assertEquals(7, overview.getRecovery7d().getPoints().size());
        assertEquals(0, overview.getRecovery7d().getTodayRecovered());
        for (AlertOverviewVO.RecoveryPoint point : overview.getRecovery7d().getPoints()) {
            assertNull(point.getAvgRecoveryMinutes());
            assertEquals(0, point.getRecoveredCount());
        }
        // 通道按配置顺序去重输出：EMAIL 在前，WECOM 在后
        List<AlertOverviewVO.ChannelMeta> channels = overview.getMeta().getChannels();
        assertEquals(2, channels.size());
        assertEquals("EMAIL", channels.get(0).getCode());
        assertTrue(channels.get(0).isEnabled());
        assertTrue(channels.get(0).isConfigured());
        assertEquals("WECOM", channels.get(1).getCode());
        assertTrue(channels.get(1).isEnabled());
        assertFalse(channels.get(1).isConfigured());
        assertEquals("≥85% · 连续 2 轮", overview.getMeta().getRules().get(1).getThreshold());
        assertEquals("≥80% · 100% 升紧急", overview.getMeta().getRules().get(2).getThreshold());
    }

    @Test
    @DisplayName("总览趋势、服务分布、热力、恢复时长与时间线按口径聚合")
    void shouldAggregateOverviewDimensions() {
        Map<String, Object> summary = new HashMap<>();
        summary.put("total", 3);
        summary.put("urgent", 1);
        summary.put("attention", 2);
        summary.put("unacknowledged", 2);
        summary.put("processing", 1);
        when(recordMapper.selectActiveSummary()).thenReturn(summary);

        List<Map<String, Object>> trendRows = new ArrayList<>();
        trendRows.add(row("bucketIndex", 0, "triggerLevel", "URGENT", "total", 2));
        trendRows.add(row("bucketIndex", 0, "triggerLevel", "ATTENTION", "total", 1));
        trendRows.add(row("bucketIndex", 11, "triggerLevel", "URGENT", "total", 3));
        trendRows.add(row("bucketIndex", 11, "triggerLevel", "ATTENTION", "total", 4));
        trendRows.add(row("bucketIndex", 99, "triggerLevel", "URGENT", "total", 99));
        trendRows.add(row("bucketIndex", 5, "triggerLevel", "OTHER", "total", 9));
        when(recordMapper.selectTrendBuckets(any(Date.class), any(Date.class))).thenReturn(trendRows);

        List<Map<String, Object>> distributionRows = new ArrayList<>();
        distributionRows.add(row("serviceName", "pmhub-system", "serviceLabel", null,
                "urgent", 1, "attention", 2, "total", 3));
        distributionRows.add(row("serviceName", "pmhub-gateway", "serviceLabel", "网关",
                "urgent", 3, "attention", 0, "total", 3));
        distributionRows.add(row("serviceName", "pmhub-project", "serviceLabel", "项目管理",
                "urgent", 0, "attention", 0, "total", 1));
        distributionRows.add(row("serviceName", "empty", "serviceLabel", "空", "urgent", 0, "attention", 0, "total", 0));
        when(recordMapper.selectServiceDistribution(any(Date.class), any(Date.class)))
                .thenReturn(distributionRows);

        List<Map<String, Object>> heatmapRows = new ArrayList<>();
        heatmapRows.add(row("serviceName", "pmhub-system", "serviceLabel", null, "bucketIndex", 0, "total", 1));
        heatmapRows.add(row("serviceName", "pmhub-system", "serviceLabel", null, "bucketIndex", 11, "total", 2));
        heatmapRows.add(row("serviceName", "pmhub-gateway", "serviceLabel", "网关", "bucketIndex", 1, "total", 5));
        heatmapRows.add(row("serviceName", "pmhub-gateway", "serviceLabel", "网关", "bucketIndex", 12, "total", 9));
        when(recordMapper.selectServiceHeatmap(any(Date.class), any(Date.class))).thenReturn(heatmapRows);

        LocalDate today = LocalDate.now();
        List<Map<String, Object>> recoveryRows = new ArrayList<>();
        recoveryRows.add(row("recoverDate", today.toString(), "recoveredCount", 2, "avgDurationSeconds", 125.0));
        recoveryRows.add(row("recoverDate", today.minusDays(8).toString(), "recoveredCount", 9,
                "avgDurationSeconds", 60.0));
        when(recordMapper.selectRecoveryByDay(any(Date.class))).thenReturn(recoveryRows);

        MonitorAlertRecord active = record(1L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        active.setTriggeredAt(new Date(System.currentTimeMillis() - 10 * 60 * 1000L));
        active.setServiceName("pmhub-system");
        active.setServiceLabel(null);
        active.setTargetName("任务中心聚合");
        active.setMetricName("线程池队列水位过高");
        active.setCurrentValue("100%（50 / 50）");
        active.setThresholdValue("80%");
        MonitorAlertRecord recovered = record(2L, "RECOVERED", "RECOVERED", "ATTENTION");
        when(recordMapper.selectActiveList()).thenReturn(Arrays.asList(active, recovered));

        AlertOverviewVO overview = service.overview();

        assertEquals(3, overview.getActive().getTotal());
        assertEquals(1, overview.getActive().getUrgent());
        assertEquals(2, overview.getActive().getAttention());
        assertEquals(2, overview.getActive().getUnacknowledged());
        assertEquals(1, overview.getActive().getProcessing());

        AlertOverviewVO.TrendPoint first = overview.getTrend24h().get(0);
        assertEquals(2, first.getUrgent());
        assertEquals(1, first.getAttention());
        AlertOverviewVO.TrendPoint last = overview.getTrend24h().get(11);
        assertEquals("现在", last.getLabel());
        assertEquals(3, last.getUrgent());
        assertEquals(4, last.getAttention());

        // 服务分布：按总数降序，空总数跳过；总数相同时按服务名升序
        assertEquals(3, overview.getServiceDistribution().size());
        assertEquals("pmhub-gateway", overview.getServiceDistribution().get(0).getServiceName());
        assertEquals("pmhub-system", overview.getServiceDistribution().get(1).getServiceName());
        assertEquals("系统管理", overview.getServiceDistribution().get(1).getServiceLabel());
        assertEquals(1, overview.getServiceDistribution().get(1).getUrgent());
        assertEquals("pmhub-project", overview.getServiceDistribution().get(2).getServiceName());

        // 热力：按总数降序，12 桶补零，越界桶忽略
        assertEquals(2, overview.getHeatmap().size());
        AlertOverviewVO.HeatmapRow gatewayRow = overview.getHeatmap().get(0);
        assertEquals("pmhub-gateway", gatewayRow.getServiceName());
        assertEquals(5, gatewayRow.getTotal());
        assertEquals(12, gatewayRow.getBuckets().size());
        assertEquals(5, gatewayRow.getBuckets().get(1));
        AlertOverviewVO.HeatmapRow systemRow = overview.getHeatmap().get(1);
        assertEquals(3, systemRow.getTotal());
        assertEquals(1, systemRow.getBuckets().get(0));
        assertEquals(2, systemRow.getBuckets().get(11));
        assertEquals("系统管理", systemRow.getServiceLabel());

        // 7 天恢复：只取窗口内日期，平均秒转分钟保留 1 位小数，最近一天是今天
        AlertOverviewVO.Recovery7d recovery = overview.getRecovery7d();
        assertEquals(2, recovery.getTodayRecovered());
        assertEquals(7, recovery.getPoints().size());
        AlertOverviewVO.RecoveryPoint todayPoint = recovery.getPoints().get(6);
        assertEquals(today.toString(), todayPoint.getDate());
        assertEquals(2, todayPoint.getRecoveredCount());
        assertEquals(2.1D, todayPoint.getAvgRecoveryMinutes());
        assertEquals(0, recovery.getPoints().get(0).getRecoveredCount());
        assertNull(recovery.getPoints().get(0).getAvgRecoveryMinutes());

        // 时间线只包含 ACTIVE 记录，持续秒数实时计算，服务展示名回退到内置映射
        assertEquals(1, overview.getTimeline().size());
        AlertOverviewVO.TimelineItem item = overview.getTimeline().get(0);
        assertEquals(1L, item.getId());
        assertEquals("ACTIVE", item.getStatus());
        assertEquals("系统管理", item.getServiceLabel());
        assertTrue(item.getDurationSeconds() >= 590L);
        assertNotNull(item.getTriggeredAt());
    }

    @Test
    @DisplayName("通道状态输出最近尝试结果，序列化不包含 webhook 或凭据字段")
    void shouldExposeChannelStatusWithoutCredentials() throws Exception {
        MonitorProperties props = new MonitorProperties();
        props.getAlert().setChannels(Arrays.asList("WECOM", "EMAIL"));
        MonitorProperties.Wecom wecom = new MonitorProperties.Wecom();
        wecom.setWebhook("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=secret-webhook-key");
        props.getAlert().setWecom(wecom);
        AlertChannel email = mock(AlertChannel.class);
        when(email.code()).thenReturn("EMAIL");
        when(email.displayName()).thenReturn("邮件通知");
        when(email.isConfigured()).thenReturn(true);
        WeComAlertChannel realWeCom = new WeComAlertChannel(props, new ObjectMapper());
        AlertChannelRegistry registry = mock(AlertChannelRegistry.class);
        when(registry.get("WECOM")).thenReturn(realWeCom);
        when(registry.get("EMAIL")).thenReturn(email);
        when(registry.all()).thenReturn(Arrays.asList(email, realWeCom));

        MonitorAlertNotifyRecord latestWeCom = new MonitorAlertNotifyRecord();
        latestWeCom.setChannelCode("wecom");
        latestWeCom.setStatus("FAILED");
        latestWeCom.setMessage("HTTP 200，errcode=93000");
        latestWeCom.setLastAttemptAt(new Date());
        MonitorAlertNotifyRecord latestEmail = new MonitorAlertNotifyRecord();
        latestEmail.setChannelCode("EMAIL");
        latestEmail.setStatus("SUCCESS");
        latestEmail.setMessage("已发送 1 封邮件");
        latestEmail.setLastAttemptAt(new Date());
        when(notifyMapper.selectLatestPerChannel()).thenReturn(Arrays.asList(latestEmail, latestWeCom));

        MonitorAlertQueryService queryService = new MonitorAlertQueryService(recordMapper, notifyMapper, registry, props);
        AlertOverviewVO overview = queryService.overview();
        List<AlertOverviewVO.ChannelMeta> channels = overview.getMeta().getChannels();
        assertEquals(2, channels.size());
        assertEquals("WECOM", channels.get(0).getCode());
        assertEquals("企业微信通知", channels.get(0).getName());
        assertTrue(channels.get(0).isConfigured());
        assertEquals("FAILED", channels.get(0).getLastStatus());
        assertNotNull(channels.get(0).getLastAttemptAt());
        assertEquals("EMAIL", channels.get(1).getCode());
        assertEquals("SUCCESS", channels.get(1).getLastStatus());

        String json = new ObjectMapper().writeValueAsString(overview.getMeta());
        assertFalse(json.contains("secret-webhook-key"));
        assertFalse(json.contains("qyapi.weixin.qq.com"));
        assertFalse(json.toLowerCase().contains("webhook"));
    }

    @Test
    @DisplayName("历史默认 7d 分页，offset 按页码换算并组装通知记录")
    void shouldQueryHistoryWithDefaultRangeAndPagination() {
        when(recordMapper.countHistory(any(Date.class), any(Date.class), eq(null), eq(null), eq(null)))
                .thenReturn(25L);
        MonitorAlertRecord first = record(11L, "RECOVERED", "RECOVERED", "URGENT");
        first.setDurationSeconds(60L);
        MonitorAlertRecord second = record(12L, "RECOVERED", "RECOVERED", "ATTENTION");
        when(recordMapper.selectHistoryPage(any(Date.class), any(Date.class), eq(null), eq(null), eq(null),
                eq(20), eq(20))).thenReturn(Arrays.asList(first, second));
        MonitorAlertNotifyRecord wecom = notify(1L, 11L, "WECOM", 2L);
        MonitorAlertNotifyRecord email = notify(2L, 11L, "EMAIL", 1L);
        MonitorAlertNotifyRecord other = notify(3L, 12L, "SMS", 3L);
        when(notifyMapper.selectByAlertIds(Arrays.asList(11L, 12L))).thenReturn(Arrays.asList(other, wecom, email));

        AlertHistoryVO history = service.history(null, null, null, null, null, null, 2, null);

        assertEquals(25L, history.getTotal());
        assertEquals(2, history.getList().size());
        AlertDetailVO row = history.getList().get(0);
        assertEquals(11L, row.getId());
        assertEquals(2, row.getNotifications().size());
        assertEquals("EMAIL", row.getNotifications().get(0).getChannelCode());
        assertEquals("WECOM", row.getNotifications().get(1).getChannelCode());
        assertEquals("SMS", history.getList().get(1).getNotifications().get(0).getChannelCode());
        assertEquals(60L, row.getDurationSeconds());

        ArgumentCaptor<Date> startCaptor = ArgumentCaptor.forClass(Date.class);
        ArgumentCaptor<Date> endCaptor = ArgumentCaptor.forClass(Date.class);
        verify(recordMapper).countHistory(startCaptor.capture(), endCaptor.capture(), eq(null), eq(null), eq(null));
        long span = endCaptor.getValue().getTime() - startCaptor.getValue().getTime();
        assertTrue(Math.abs(span - 7L * 24 * 3600 * 1000) < 5000L);
        verify(recordMapper).selectHistoryPage(startCaptor.capture(), endCaptor.capture(), eq(null), eq(null),
                eq(null), eq(20), eq(20));
        verify(notifyMapper).selectByAlertIds(Arrays.asList(11L, 12L));
    }

    @Test
    @DisplayName("历史支持自定义日期/时间字符串、筛选条件归一化与空结果直接返回")
    void shouldSupportCustomTimeAndFilters() {
        when(recordMapper.countHistory(any(Date.class), any(Date.class), eq("URGENT"), eq("pmhub-system"),
                eq("PROCESSING"))).thenReturn(0L);

        AlertHistoryVO empty = service.history("24h", "2026-12-20", "2026-12-21",
                " urgent ", " pmhub-system ", "processing", 1, 50);

        assertEquals(0L, empty.getTotal());
        assertTrue(empty.getList().isEmpty());
        verify(recordMapper, never()).selectHistoryPage(any(), any(), any(), any(), any(), anyInt(), anyInt());

        ZoneId zone = ZoneId.systemDefault();
        Date expectedStart = Date.from(LocalDateTime.of(2026, 12, 20, 0, 0, 0).atZone(zone).toInstant());
        Date expectedEnd = Date.from(LocalDateTime.of(2026, 12, 21, 23, 59, 59).atZone(zone).toInstant());
        verify(recordMapper).countHistory(expectedStart, expectedEnd, "URGENT", "pmhub-system", "PROCESSING");

        // 带 T 的时间格式与 24h/30d 范围合法
        when(recordMapper.countHistory(any(Date.class), any(Date.class), eq(null), eq(null), eq(null)))
                .thenReturn(0L);
        service.history("30d", null, null, null, null, null, null, null);
        service.history("24H", null, null, null, null, null, null, 100);
        service.history(null, "2026-12-20T08:30:00", "2026-12-20T09:00:00", null, null, null, 1, 1);
        verify(recordMapper, times(3)).countHistory(any(Date.class), any(Date.class), eq(null), eq(null), eq(null));
    }

    @Test
    @DisplayName("历史非法参数全部抛出明确异常，分页 offset 溢出封顶")
    void shouldRejectInvalidHistoryParamsAndCapOffset() {
        assertThrows(IllegalArgumentException.class, () -> service.history("2d", null, null, null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, "2026-12-20", null, null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, "2026-12-20", null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, "2026-12-21", "2026-12-20", null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, "2026/12/20", "2026-12-21", null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, "2026-12-20 10:00", "2026-12-20 11:00", null, null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, "INFO", null, null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, null, null, "DONE", 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, null,
                "a".repeat(65), null, 1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, null, null, null, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, null, null, null, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> service.history(null, null, null, null, null, null, 1, 101));

        when(recordMapper.countHistory(any(Date.class), any(Date.class), eq(null), eq(null), eq(null))).thenReturn(1L);
        when(recordMapper.selectHistoryPage(any(Date.class), any(Date.class), eq(null), eq(null), eq(null),
                eq(Integer.MAX_VALUE), eq(100))).thenReturn(Collections.emptyList());
        AlertHistoryVO history = service.history(null, null, null, null, null, null, Integer.MAX_VALUE, 100);
        assertEquals(1L, history.getTotal());
        assertTrue(history.getList().isEmpty());
        verify(recordMapper).selectHistoryPage(any(Date.class), any(Date.class), eq(null), eq(null), eq(null),
                eq(Integer.MAX_VALUE), eq(100));
    }

    @Test
    @DisplayName("详情校验 ID、返回通知列表并计算恢复时长，不存在时抛出异常")
    void shouldBuildDetailAndValidateMissingRecord() {
        assertThrows(IllegalArgumentException.class, () -> service.detail(null));
        assertThrows(IllegalArgumentException.class, () -> service.detail(0L));
        assertThrows(IllegalArgumentException.class, () -> service.detail(-5L));
        when(recordMapper.selectById(99L)).thenReturn(null);
        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class, () -> service.detail(99L));
        assertEquals("告警记录不存在", missing.getMessage());

        MonitorAlertRecord recovered = record(5L, "RECOVERED", "RECOVERED", "ATTENTION");
        recovered.setServiceName("pmhub-unknown");
        recovered.setServiceLabel(null);
        recovered.setTriggeredAt(new Date(1_000_000L));
        recovered.setRecoveredAt(new Date(1_060_000L));
        recovered.setDurationSeconds(null);
        when(recordMapper.selectById(5L)).thenReturn(recovered);
        when(notifyMapper.selectByAlertId(5L)).thenReturn(null);

        AlertDetailVO detail = service.detail(5L);

        assertEquals(5L, detail.getId());
        assertEquals("pmhub-unknown", detail.getServiceLabel());
        assertEquals(60L, detail.getDurationSeconds());
        assertTrue(detail.getNotifications().isEmpty());

        // active 记录 duration 按当前时间计算；durationSeconds 已有值时直接使用
        MonitorAlertRecord active = record(6L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        active.setTriggeredAt(new Date(System.currentTimeMillis() - 120_000L));
        active.setServiceName("pmhub-monitor");
        active.setServiceLabel(null);
        active.setDurationSeconds(999L);
        when(recordMapper.selectById(6L)).thenReturn(active);
        when(notifyMapper.selectByAlertId(6L)).thenReturn(Collections.emptyList());
        AlertDetailVO activeDetail = service.detail(6L);
        assertEquals("监控服务", activeDetail.getServiceLabel());
        assertEquals(999L, activeDetail.getDurationSeconds());
    }

    @Test
    @DisplayName("处理成功更新为处理中并返回最新详情，处理人空时回退管理员")
    void shouldHandleUnacknowledgedAlert() {
        MonitorAlertRecord record = record(7L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        when(recordMapper.selectById(7L)).thenReturn(record);
        when(recordMapper.markProcessing(eq(7L), eq(100L), eq("张三"), any(Date.class))).thenAnswer(invocation -> {
            record.setHandleStatus("PROCESSING");
            record.setHandlerId(100L);
            record.setHandlerName("张三");
            record.setHandledAt(invocation.getArgument(3));
            return 1;
        });
        when(notifyMapper.selectByAlertId(7L)).thenReturn(Collections.emptyList());

        AlertDetailVO detail = service.handle(7L, 100L, " 张三 ");

        assertEquals("PROCESSING", detail.getHandleStatus());
        assertEquals("张三", detail.getHandlerName());
        assertEquals(100L, record.getHandlerId());
        assertNotNull(record.getHandledAt());

        MonitorAlertRecord second = record(8L, "ACTIVE", "UNACKNOWLEDGED", "ATTENTION");
        when(recordMapper.selectById(8L)).thenReturn(second);
        when(recordMapper.markProcessing(eq(8L), eq(101L), eq("管理员"), any(Date.class))).thenAnswer(invocation -> {
            second.setHandleStatus("PROCESSING");
            second.setHandlerName("管理员");
            second.setHandledAt(invocation.getArgument(3));
            return 1;
        });
        when(notifyMapper.selectByAlertId(8L)).thenReturn(Collections.emptyList());
        AlertDetailVO secondDetail = service.handle(8L, 101L, "   ");
        assertEquals("管理员", secondDetail.getHandlerName());
    }

    @Test
    @DisplayName("重复处理、已恢复、状态不支持与不存在均拒绝，不执行条件更新")
    void shouldRejectNonHandleableAlerts() {
        assertThrows(IllegalArgumentException.class, () -> service.handle(null, 1L, "张三"));

        when(recordMapper.selectById(50L)).thenReturn(null);
        assertEquals("告警记录不存在",
                assertThrows(IllegalArgumentException.class, () -> service.handle(50L, 1L, "张三")).getMessage());

        MonitorAlertRecord processing = record(51L, "ACTIVE", "PROCESSING", "URGENT");
        processing.setHandlerName("李四");
        when(recordMapper.selectById(51L)).thenReturn(processing);
        assertEquals("该告警已由 李四 处理中，无需重复处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(51L, 1L, "张三")).getMessage());

        MonitorAlertRecord processingNoName = record(52L, "ACTIVE", "PROCESSING", "URGENT");
        when(recordMapper.selectById(52L)).thenReturn(processingNoName);
        assertEquals("该告警已由 其他用户 处理中，无需重复处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(52L, 1L, "张三")).getMessage());

        MonitorAlertRecord recoveredByStatus = record(53L, "RECOVERED", "UNACKNOWLEDGED", "URGENT");
        when(recordMapper.selectById(53L)).thenReturn(recoveredByStatus);
        assertEquals("该告警已恢复，无需处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(53L, 1L, "张三")).getMessage());

        MonitorAlertRecord recoveredByHandle = record(54L, "ACTIVE", "RECOVERED", "URGENT");
        when(recordMapper.selectById(54L)).thenReturn(recoveredByHandle);
        assertEquals("该告警已恢复，无需处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(54L, 1L, "张三")).getMessage());

        MonitorAlertRecord unsupported = record(55L, "ACTIVE", "UNKNOWN", "URGENT");
        when(recordMapper.selectById(55L)).thenReturn(unsupported);
        assertEquals("该告警当前状态不支持处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(55L, 1L, "张三")).getMessage());

        verify(recordMapper, never()).markProcessing(any(), any(), any(), any());
    }

    @Test
    @DisplayName("并发认领条件更新失败时读取最新状态并给出准确提示")
    void shouldReportAccurateMessageWhenConditionalUpdateLosesRace() {
        MonitorAlertRecord initial = record(60L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        MonitorAlertRecord latestProcessing = record(60L, "ACTIVE", "PROCESSING", "URGENT");
        latestProcessing.setHandlerName("王五");
        when(recordMapper.selectById(60L)).thenReturn(initial, latestProcessing);
        when(recordMapper.markProcessing(eq(60L), eq(9L), eq("张三"), any(Date.class))).thenReturn(0);
        assertEquals("该告警已由 王五 处理中，无需重复处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(60L, 9L, "张三")).getMessage());

        MonitorAlertRecord initialRace = record(61L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        MonitorAlertRecord latestRecovered = record(61L, "RECOVERED", "RECOVERED", "URGENT");
        when(recordMapper.selectById(61L)).thenReturn(initialRace, latestRecovered);
        when(recordMapper.markProcessing(eq(61L), eq(9L), eq("张三"), any(Date.class))).thenReturn(0);
        assertEquals("该告警已恢复，无需处理",
                assertThrows(IllegalArgumentException.class, () -> service.handle(61L, 9L, "张三")).getMessage());

        MonitorAlertRecord initialGone = record(62L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        when(recordMapper.selectById(62L)).thenReturn(initialGone, (MonitorAlertRecord) null);
        when(recordMapper.markProcessing(eq(62L), eq(9L), eq("张三"), any(Date.class))).thenReturn(0);
        assertEquals("告警记录不存在",
                assertThrows(IllegalArgumentException.class, () -> service.handle(62L, 9L, "张三")).getMessage());

        MonitorAlertRecord initialStill = record(63L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        MonitorAlertRecord latestStill = record(63L, "ACTIVE", "UNACKNOWLEDGED", "URGENT");
        when(recordMapper.selectById(63L)).thenReturn(initialStill, latestStill);
        when(recordMapper.markProcessing(eq(63L), eq(9L), eq("张三"), any(Date.class))).thenReturn(0);
        assertEquals("该告警状态已变化，请刷新后重试",
                assertThrows(IllegalArgumentException.class, () -> service.handle(63L, 9L, "张三")).getMessage());
        verify(notifyMapper, never()).selectByAlertId(any());
    }

    private Map<String, Object> row(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return map;
    }

    private MonitorAlertRecord record(Long id, String status, String handleStatus, String level) {
        MonitorAlertRecord record = new MonitorAlertRecord();
        record.setId(id);
        record.setStatus(status);
        record.setHandleStatus(handleStatus);
        record.setLevel(level);
        record.setTriggerLevel(level);
        record.setServiceName("pmhub-system");
        record.setServiceLabel("系统管理");
        record.setTargetName("系统管理");
        return record;
    }

    private MonitorAlertNotifyRecord notify(Long id, Long alertId, String channelCode, Long idForSort) {
        MonitorAlertNotifyRecord notify = new MonitorAlertNotifyRecord();
        notify.setId(idForSort);
        notify.setAlertId(alertId);
        notify.setChannelCode(channelCode);
        notify.setChannelName(channelCode);
        notify.setStatus("SUCCESS");
        notify.setMessage("ok");
        return notify;
    }
}