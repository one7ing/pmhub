package com.laigeoffer.pmhub.workflow.notify.service.impl;

import com.laigeoffer.pmhub.workflow.notify.domain.NotifyMessage;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyRequest;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyMessageMapper;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 通用通知服务测试：验证站内通知与外部发件箱双链路、异常隔离和参数校验。
 */
@ExtendWith(MockitoExtension.class)
class NotifyServiceImplTest {

    @Mock
    private NotifyMessageMapper notifyMessageMapper;

    @Mock
    private INotifyOutboxService notifyOutboxService;

    private NotifyServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NotifyServiceImpl(notifyMessageMapper, notifyOutboxService);
    }

    /**
     * 正常请求：写一条站内通知，并按相同内容入队外部通知。
     */
    @Test
    void shouldWriteStationMessageAndEnqueueOutbox() {
        NotifyRequest request = request();

        service.send(request);

        ArgumentCaptor<NotifyMessage> captor = ArgumentCaptor.forClass(NotifyMessage.class);
        verify(notifyMessageMapper).insert(captor.capture());
        NotifyMessage message = captor.getValue();
        assertEquals(102L, message.getUserId());
        assertEquals("APPLY_TODO", message.getBizType());
        assertEquals("a1", message.getBizId());
        assertEquals("待办标题", message.getTitle());
        assertEquals("待办正文", message.getContent());
        assertEquals(0, message.getReadFlag());
        assertNotNull(message.getCreatedTime());
        verify(notifyOutboxService).enqueueRaw(eq("APPLY_TODO"), eq("a1"), eq(2),
                eq(102L), eq("李四"), eq("待办标题"), eq("待办正文"));
    }

    /**
     * 站内写库失败不抛出，也不影响外部通知入队。
     */
    @Test
    void shouldSwallowStationFailureAndStillEnqueueOutbox() {
        doThrow(new RuntimeException("db down")).when(notifyMessageMapper).insert(any(NotifyMessage.class));

        assertDoesNotThrow(() -> service.send(request()));

        verify(notifyOutboxService).enqueueRaw(anyString(), anyString(), anyInt(), anyLong(),
                anyString(), anyString(), anyString());
    }

    /**
     * 外部入队抛异常时不向调用方透出。
     */
    @Test
    void shouldSwallowOutboxFailure() {
        doThrow(new RuntimeException("outbox down")).when(notifyOutboxService)
                .enqueueRaw(anyString(), anyString(), anyInt(), anyLong(), anyString(), anyString(), anyString());

        assertDoesNotThrow(() -> service.send(request()));
        verify(notifyMessageMapper).insert(any(NotifyMessage.class));
    }

    /**
     * 参数不完整时两条链路都不执行。
     */
    @Test
    void shouldSkipInvalidRequest() {
        service.send(null);
        NotifyRequest missingReceiver = request();
        missingReceiver.setReceiverId(null);
        service.send(missingReceiver);
        NotifyRequest missingTitle = request();
        missingTitle.setTitle(" ");
        service.send(missingTitle);

        verifyNoInteractions(notifyMessageMapper);
        verify(notifyOutboxService, never()).enqueueRaw(anyString(), anyString(), anyInt(), anyLong(),
                anyString(), anyString(), anyString());
    }

    /**
     * 超长标题和正文按站内表字段长度截断。
     */
    @Test
    void shouldTruncateStationContent() {
        NotifyRequest request = request();
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 1200; i++) {
            longText.append('字');
        }
        request.setTitle(longText.toString());
        request.setContent(longText.toString());

        service.send(request);

        ArgumentCaptor<NotifyMessage> captor = ArgumentCaptor.forClass(NotifyMessage.class);
        verify(notifyMessageMapper).insert(captor.capture());
        assertEquals(200, captor.getValue().getTitle().length());
        assertEquals(1000, captor.getValue().getContent().length());
    }

    private NotifyRequest request() {
        NotifyRequest request = new NotifyRequest();
        request.setBizType("APPLY_TODO");
        request.setBizId("a1");
        request.setRound(2);
        request.setReceiverId(102L);
        request.setReceiverName("李四");
        request.setTitle("待办标题");
        request.setContent("待办正文");
        return request;
    }
}