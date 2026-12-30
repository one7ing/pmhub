package com.laigeoffer.pmhub.monitor.alert.channel;

import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertNotifyRecord;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警通知分发测试：多渠道隔离、静默期、失败重试、未配置跳过与配置补齐补发。
 */
class AlertDispatcherTest {

    private MonitorProperties properties;
    private MonitorAlertNotifyRecordMapper notifyMapper;
    private AlertChannel emailChannel;
    private AlertChannel wecomChannel;
    private AlertDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        properties = new MonitorProperties();
        properties.getAlert().setChannels(Arrays.asList("EMAIL", "WECOM"));
        properties.getAlert().setSilenceMinutes(30);

        notifyMapper = mock(MonitorAlertNotifyRecordMapper.class);
        emailChannel = mock(AlertChannel.class);
        wecomChannel = mock(AlertChannel.class);
        when(emailChannel.code()).thenReturn("EMAIL");
        when(emailChannel.displayName()).thenReturn("邮件通知");
        when(emailChannel.isConfigured()).thenReturn(true);
        when(wecomChannel.code()).thenReturn("WECOM");
        when(wecomChannel.displayName()).thenReturn("企业微信通知");
        when(wecomChannel.isConfigured()).thenReturn(true);
        when(emailChannel.send(any(AlertMessage.class)))
                .thenReturn(AlertSendResult.sent("告警邮件已发送", "2 位收件人", new Date()));
        when(wecomChannel.send(any(AlertMessage.class)))
                .thenReturn(AlertSendResult.sent("企业微信消息已发送", "告警群机器人", new Date()));

        AlertChannelRegistry registry = new AlertChannelRegistry(Arrays.asList(emailChannel, wecomChannel));
        dispatcher = new AlertDispatcher(registry, notifyMapper, properties);
    }

    @Test
    @DisplayName("新告警按配置顺序发送到全部渠道并写入成功记录")
    void shouldDispatchNewAlertToAllEnabledChannels() {
        when(notifyMapper.selectByAlertAndChannel(eq(1L), anyString())).thenReturn(null);

        dispatcher.dispatchNew(alert());

        verify(emailChannel).send(any(AlertMessage.class));
        verify(wecomChannel).send(any(AlertMessage.class));
        ArgumentCaptor<MonitorAlertNotifyRecord> captor = ArgumentCaptor.forClass(MonitorAlertNotifyRecord.class);
        verify(notifyMapper, times(2)).insert(captor.capture());
        List<MonitorAlertNotifyRecord> records = captor.getAllValues();
        assertEquals("EMAIL", records.get(0).getChannelCode());
        assertEquals("SENT", records.get(0).getStatus());
        assertEquals("2 位收件人", records.get(0).getTargetSummary());
        assertNotNull(records.get(0).getSentAt());
        assertNull(records.get(0).getNextRetryAt());
        assertEquals("WECOM", records.get(1).getChannelCode());
        assertEquals("SENT", records.get(1).getStatus());
    }

    @Test
    @DisplayName("一个渠道抛异常不影响其他渠道，失败记录写入 5 分钟后重试")
    void shouldIsolateChannelFailureAndScheduleRetry() {
        when(notifyMapper.selectByAlertAndChannel(eq(1L), eq("EMAIL"))).thenReturn(null);
        when(notifyMapper.selectByAlertAndChannel(eq(1L), eq("WECOM"))).thenReturn(null);
        when(emailChannel.send(any(AlertMessage.class))).thenThrow(new IllegalStateException("smtp down"));

        long before = System.currentTimeMillis();
        dispatcher.dispatchNew(alert());

        verify(wecomChannel).send(any(AlertMessage.class));
        ArgumentCaptor<MonitorAlertNotifyRecord> captor = ArgumentCaptor.forClass(MonitorAlertNotifyRecord.class);
        verify(notifyMapper, times(2)).insert(captor.capture());
        MonitorAlertNotifyRecord emailRecord = captor.getAllValues().stream()
                .filter(r -> "EMAIL".equals(r.getChannelCode())).findFirst().orElse(null);
        assertNotNull(emailRecord);
        assertEquals("FAILED", emailRecord.getStatus());
        assertEquals(1, emailRecord.getRetryCount());
        assertTrue(emailRecord.getMessage().contains("smtp down"));
        assertTrue(emailRecord.getNextRetryAt().getTime() >= before + AlertDispatcher.RETRY_DELAY_MILLIS);
    }

    @Test
    @DisplayName("活动告警在静默期内不重复发送，到期后再次发送")
    void shouldRespectSilenceIntervalForOngoingAlert() {
        MonitorAlertNotifyRecord sent = notify(1L, "EMAIL", "SENT");
        sent.setSentAt(new Date(System.currentTimeMillis() - 10 * 60 * 1000L));
        MonitorAlertNotifyRecord wecomSent = notify(1L, "WECOM", "SENT");
        wecomSent.setSentAt(new Date(System.currentTimeMillis() - 10 * 60 * 1000L));
        when(notifyMapper.selectByAlertAndChannel(1L, "EMAIL")).thenReturn(sent);
        when(notifyMapper.selectByAlertAndChannel(1L, "WECOM")).thenReturn(wecomSent);

        dispatcher.dispatchOngoing(alert());

        verify(emailChannel, never()).send(any(AlertMessage.class));
        verify(wecomChannel, never()).send(any(AlertMessage.class));
        verify(notifyMapper, never()).updateById(any(MonitorAlertNotifyRecord.class));

        sent.setSentAt(new Date(System.currentTimeMillis() - 31 * 60 * 1000L));
        dispatcher.dispatchOngoing(alert());

        verify(emailChannel).send(any(AlertMessage.class));
        verify(notifyMapper).updateById(sent);
        assertEquals("SENT", sent.getStatus());
    }

    @Test
    @DisplayName("失败记录到达重试时间才重发，未配置跳过且配置补齐后立即补发")
    void shouldRetryFailedAndResendSkippedAfterConfigured() {
        MonitorAlertNotifyRecord failed = notify(1L, "EMAIL", "FAILED");
        failed.setRetryCount(1);
        failed.setNextRetryAt(new Date(System.currentTimeMillis() + 60_000L));
        MonitorAlertNotifyRecord skipped = notify(1L, "WECOM", "SKIPPED");
        when(notifyMapper.selectByAlertAndChannel(1L, "EMAIL")).thenReturn(failed);
        when(notifyMapper.selectByAlertAndChannel(1L, "WECOM")).thenReturn(skipped);

        dispatcher.dispatchOngoing(alert());

        // 邮件未到重试时间、企微已配置但跳过记录需要补齐补发
        verify(emailChannel, never()).send(any(AlertMessage.class));
        verify(wecomChannel).send(any(AlertMessage.class));
        ArgumentCaptor<MonitorAlertNotifyRecord> captor = ArgumentCaptor.forClass(MonitorAlertNotifyRecord.class);
        verify(notifyMapper).updateById(captor.capture());
        assertEquals("WECOM", captor.getValue().getChannelCode());
        assertEquals("SENT", captor.getValue().getStatus());

        // 邮件到达重试时间后重试成功，失败计数清零
        failed.setNextRetryAt(new Date(System.currentTimeMillis() - 1_000L));
        dispatcher.dispatchOngoing(alert());

        verify(emailChannel).send(any(AlertMessage.class));
        assertEquals("SENT", failed.getStatus());
        assertEquals(0, failed.getRetryCount());
        assertNull(failed.getNextRetryAt());
    }

    @Test
    @DisplayName("未启用的渠道不发送，未知渠道编码不影响已启用渠道")
    void shouldOnlyDispatchEnabledAndKnownChannels() {
        properties.getAlert().setChannels(Arrays.asList("EMAIL", "UNKNOWN"));
        when(notifyMapper.selectByAlertAndChannel(1L, "EMAIL")).thenReturn(null);

        dispatcher.dispatchNew(alert());

        verify(emailChannel).send(any(AlertMessage.class));
        verify(wecomChannel, never()).send(any(AlertMessage.class));
        verify(notifyMapper, times(1)).insert(any(MonitorAlertNotifyRecord.class));
    }

    private MonitorAlertRecord alert() {
        MonitorAlertRecord alert = new MonitorAlertRecord();
        alert.setId(1L);
        alert.setAlertKey("pool-queue:pmhub-system:instance:taskCenterExecutor");
        alert.setLevel("URGENT");
        alert.setTriggerLevel("URGENT");
        alert.setServiceName("pmhub-system");
        alert.setServiceLabel("系统管理");
        alert.setTargetName("任务中心聚合");
        alert.setMetricName("队列水位过高");
        alert.setCurrentValue("100%（50 / 50）");
        alert.setThresholdValue("80%");
        alert.setMessage("线程池队列水位达到 100%");
        alert.setAdvice("检查任务执行情况");
        alert.setStatus("ACTIVE");
        alert.setHandleStatus("UNACKNOWLEDGED");
        alert.setTriggeredAt(new Date());
        alert.setLastSeenAt(new Date());
        return alert;
    }

    private MonitorAlertNotifyRecord notify(Long alertId, String code, String status) {
        MonitorAlertNotifyRecord record = new MonitorAlertNotifyRecord();
        record.setId(10L);
        record.setAlertId(alertId);
        record.setChannelCode(code);
        record.setStatus(status);
        record.setRetryCount(0);
        return record;
    }
}