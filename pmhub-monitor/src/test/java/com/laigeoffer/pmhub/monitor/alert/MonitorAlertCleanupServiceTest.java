package com.laigeoffer.pmhub.monitor.alert;

import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警历史清理服务测试。
 */
class MonitorAlertCleanupServiceTest {

    private MonitorAlertRecordMapper recordMapper;
    private MonitorAlertNotifyRecordMapper notifyMapper;
    private MonitorProperties properties;
    private MonitorAlertCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        recordMapper = mock(MonitorAlertRecordMapper.class);
        notifyMapper = mock(MonitorAlertNotifyRecordMapper.class);
        properties = new MonitorProperties();
        properties.getAlert().setHistoryRetainDays(30);
        cleanupService = new MonitorAlertCleanupService(recordMapper, notifyMapper, properties);
    }

    @Test
    @DisplayName("先删通知记录再删告警记录，清理完不足一批即结束")
    void shouldDeleteNotifyBeforeRecords() {
        List<Long> ids = Arrays.asList(1L, 2L);
        when(recordMapper.selectRecoveredIdsBefore(any(), anyInt())).thenReturn(ids);
        when(recordMapper.deleteBatchIds(ids)).thenReturn(2);

        int deleted = cleanupService.cleanupExpired();

        assertEquals(2, deleted);
        verify(notifyMapper).deleteByAlertIds(ids);
        verify(recordMapper).deleteBatchIds(ids);
    }

    @Test
    @DisplayName("没有过期记录时不执行删除")
    void shouldDoNothingWhenNoExpiredRecords() {
        when(recordMapper.selectRecoveredIdsBefore(any(), anyInt())).thenReturn(Collections.emptyList());

        int deleted = cleanupService.cleanupExpired();

        assertEquals(0, deleted);
        verify(notifyMapper, never()).deleteByAlertIds(anyList());
        verify(recordMapper, never()).deleteBatchIds(anyList());
    }
}