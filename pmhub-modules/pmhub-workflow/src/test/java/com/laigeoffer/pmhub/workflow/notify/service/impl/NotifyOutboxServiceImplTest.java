package com.laigeoffer.pmhub.workflow.notify.service.impl;

import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.notify.channel.NotifyChannel;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyOutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 发件箱服务测试：入队、发送前占用、成功/失败/跳过、人工重发与清理。
 */
@ExtendWith(MockitoExtension.class)
class NotifyOutboxServiceImplTest {

    @Mock
    private NotifyOutboxMapper outboxMapper;

    @Mock
    private UserFeignService userFeignService;

    @Mock
    private ThreadPoolTaskExecutor executor;

    @Mock
    private NotifyChannel emailChannel;

    @Mock
    private NotifyChannel wecomChannel;

    private NotifyOutboxServiceImpl service;

    @BeforeEach
    void setUp() {
        when(emailChannel.code()).thenReturn("EMAIL");
        when(wecomChannel.code()).thenReturn("WECOM");
        service = new NotifyOutboxServiceImpl(outboxMapper, userFeignService, executor,
                Arrays.asList(emailChannel, wecomChannel));
        ReflectionTestUtils.setField(service, "channelConfig", "EMAIL,WECOM");
        ReflectionTestUtils.setField(service, "batchSize", 30);
        ReflectionTestUtils.setField(service, "retentionDays", 30);
        service.initChannels();
    }

    /**
     * 入队按启用渠道各写一条，初始状态待发送且不依赖 msg_key。
     */
    @Test
    void shouldEnqueueOneRecordPerChannel() {
        service.enqueueRaw("APPLY_TODO", "a1", 2, 102L, "李四", "待办标题", "待办正文");

        ArgumentCaptor<NotifyOutbox> captor = ArgumentCaptor.forClass(NotifyOutbox.class);
        verify(outboxMapper, times(2)).insert(captor.capture());
        List<NotifyOutbox> records = captor.getAllValues();
        assertEquals("EMAIL", records.get(0).getChannel());
        assertEquals("WECOM", records.get(1).getChannel());
        assertEquals(0, records.get(0).getStatus());
        assertEquals(0, records.get(0).getRetryCount());
        assertNull(records.get(0).getNextTime());
        assertEquals("a1", records.get(0).getBizId());
        assertEquals(2, records.get(0).getRound());
        assertEquals(102L, records.get(0).getReceiverId());
    }

    /**
     * 发送前条件占用成功后解析邮箱并发送，成功后按 id 标记已发送。
     */
    @Test
    void shouldClaimResolveAddressAndMarkSent() throws Exception {
        NotifyOutbox candidate = candidate(101L);
        NotifyOutbox detail = detail(101L, "EMAIL", 0);
        when(outboxMapper.selectCandidates(8, 30)).thenReturn(Collections.singletonList(candidate));
        when(outboxMapper.claim(eq(101L), any(Date.class))).thenReturn(1);
        when(outboxMapper.selectById(101L)).thenReturn(detail);
        when(emailChannel.requiresAddress()).thenReturn(true);
        when(emailChannel.addressUsable("lisi@qq.com")).thenReturn(true);
        when(userFeignService.listOfInner(any(SysUserDTO.class), eq(SecurityConstants.INNER)))
                .thenReturn(R.ok(Collections.singletonList(user("lisi@qq.com", "李四"))));
        stubSyncExecutor();

        int count = service.dispatch();

        assertEquals(1, count);
        verify(outboxMapper).fillReceiver(101L, "lisi@qq.com", "李四");
        verify(emailChannel).send(detail);
        verify(outboxMapper).markSent(101L);
    }

    /**
     * 条件占用失败时直接跳过，不读取详情也不发送。
     */
    @Test
    void shouldSkipWhenClaimFails() throws Exception {
        NotifyOutbox candidate = candidate(102L);
        when(outboxMapper.selectCandidates(8, 30)).thenReturn(Collections.singletonList(candidate));
        when(outboxMapper.claim(eq(102L), any(Date.class))).thenReturn(0);
        stubSyncExecutor();

        service.dispatch();

        verify(outboxMapper, never()).selectById(anyLong());
        verify(outboxMapper, never()).markSent(anyLong());
        verify(emailChannel, never()).send(any(NotifyOutbox.class));
    }

    /**
     * 接收人未配置邮箱时标记已跳过，不发送、不重试。
     */
    @Test
    void shouldSkipWhenReceiverHasNoEmail() throws Exception {
        NotifyOutbox candidate = candidate(103L);
        NotifyOutbox detail = detail(103L, "EMAIL", 0);
        when(outboxMapper.selectCandidates(8, 30)).thenReturn(Collections.singletonList(candidate));
        when(outboxMapper.claim(eq(103L), any(Date.class))).thenReturn(1);
        when(outboxMapper.selectById(103L)).thenReturn(detail);
        when(emailChannel.requiresAddress()).thenReturn(true);
        when(userFeignService.listOfInner(any(SysUserDTO.class), eq(SecurityConstants.INNER)))
                .thenReturn(R.ok(Collections.singletonList(user(" ", "王五"))));
        stubSyncExecutor();

        service.dispatch();

        verify(outboxMapper).markSkipped(103L, "接收人未配置邮箱");
        verify(emailChannel, never()).send(any(NotifyOutbox.class));
        verify(outboxMapper, never()).markSent(anyLong());
    }

    /**
     * 查询用户服务异常时按可重试失败处理，设置退避时间并保持待发送。
     */
    @Test
    void shouldRetryWhenResolveReceiverFails() throws Exception {
        NotifyOutbox candidate = candidate(104L);
        NotifyOutbox detail = detail(104L, "EMAIL", 0);
        when(outboxMapper.selectCandidates(8, 30)).thenReturn(Collections.singletonList(candidate));
        when(outboxMapper.claim(eq(104L), any(Date.class))).thenReturn(1);
        when(outboxMapper.selectById(104L)).thenReturn(detail);
        when(emailChannel.requiresAddress()).thenReturn(true);
        when(userFeignService.listOfInner(any(SysUserDTO.class), eq(SecurityConstants.INNER)))
                .thenThrow(new RuntimeException("system down"));
        stubSyncExecutor();

        service.dispatch();

        verify(outboxMapper).markFailed(eq(104L), eq(0), any(Date.class), contains("解析收件地址失败"));
        verify(emailChannel, never()).send(any(NotifyOutbox.class));
    }

    /**
     * 第 8 次发送失败后转为失败待处理，清空下次时间。
     */
    @Test
    void shouldMarkFailedAfterRetryExhausted() throws Exception {
        NotifyOutbox candidate = candidate(105L);
        NotifyOutbox detail = detail(105L, "EMAIL", 7);
        detail.setReceiverAddr("lisi@qq.com");
        when(outboxMapper.selectCandidates(8, 30)).thenReturn(Collections.singletonList(candidate));
        when(outboxMapper.claim(eq(105L), any(Date.class))).thenReturn(1);
        when(outboxMapper.selectById(105L)).thenReturn(detail);
        when(emailChannel.requiresAddress()).thenReturn(true);
        when(emailChannel.addressUsable("lisi@qq.com")).thenReturn(true);
        doThrow(new RuntimeException("smtp timeout")).when(emailChannel).send(detail);
        stubSyncExecutor();

        service.dispatch();

        verify(outboxMapper).markFailed(eq(105L), eq(2), isNull(), contains("smtp timeout"));
    }

    /**
     * 人工重发只允许失败待处理记录，且只重置状态，不同步发送。
     */
    @Test
    void shouldResendOnlyFailedRecord() throws Exception {
        NotifyOutbox failed = detail(106L, "EMAIL", 8);
        failed.setStatus(2);
        when(outboxMapper.selectById(106L)).thenReturn(failed);
        when(outboxMapper.reset(106L)).thenReturn(1);

        assertTrue(service.resend(106L));

        verify(outboxMapper).reset(106L);
        verify(emailChannel, never()).send(any(NotifyOutbox.class));
        verifyNoMoreInteractions(outboxMapper);
    }

    /**
     * 非失败待处理状态不允许重发。
     */
    @Test
    void shouldRejectResendForNonFailedRecord() throws Exception {
        NotifyOutbox sent = detail(107L, "EMAIL", 0);
        sent.setStatus(1);
        when(outboxMapper.selectById(107L)).thenReturn(sent);

        assertThrows(ServiceException.class, () -> service.resend(107L));

        verify(outboxMapper, never()).reset(anyLong());
        verify(emailChannel, never()).send(any(NotifyOutbox.class));
    }

    /**
     * 记录不存在或重置时状态已变化都返回业务异常。
     */
    @Test
    void shouldRejectResendWhenRecordMissingOrStateChanged() {
        when(outboxMapper.selectById(108L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.resend(108L));

        NotifyOutbox failed = detail(109L, "EMAIL", 8);
        failed.setStatus(2);
        when(outboxMapper.selectById(109L)).thenReturn(failed);
        when(outboxMapper.reset(109L)).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.resend(109L));
    }

    /**
     * 清理删除已发送/已跳过记录，按批处理并在不足一批时停止。
     */
    @Test
    void shouldCleanupFinishedRecordsInBatches() {
        when(outboxMapper.deleteFinishedBefore(any(Date.class), eq(1000))).thenReturn(3);

        int total = service.cleanup();

        assertEquals(3, total);
        verify(outboxMapper, times(1)).deleteFinishedBefore(any(Date.class), eq(1000));
    }

    /**
     * 未配置渠道或请求不完整时不入队。
     */
    @Test
    void shouldNotEnqueueInvalidRequest() {
        service.enqueueRaw("APPLY_TODO", "a1", 1, 102L, "李四", " ", "正文");
        service.enqueueRaw("APPLY_TODO", "a1", 1, null, "李四", "标题", "正文");

        verify(outboxMapper, never()).insert(any(NotifyOutbox.class));
    }

    private void stubSyncExecutor() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
    }

    private NotifyOutbox candidate(Long id) {
        NotifyOutbox msg = new NotifyOutbox();
        msg.setId(id);
        msg.setStatus(0);
        msg.setRetryCount(0);
        return msg;
    }

    private NotifyOutbox detail(Long id, String channel, int retryCount) {
        NotifyOutbox msg = new NotifyOutbox();
        msg.setId(id);
        msg.setBizType("APPLY_TODO");
        msg.setBizId("a1");
        msg.setRound(1);
        msg.setChannel(channel);
        msg.setReceiverId(102L);
        msg.setReceiverName(null);
        msg.setTitle("待办标题");
        msg.setContent("待办正文");
        msg.setStatus(0);
        msg.setRetryCount(retryCount);
        return msg;
    }

    private SysUserVO user(String email, String nickName) {
        SysUserVO user = new SysUserVO();
        user.setEmail(email);
        user.setNickName(nickName);
        return user;
    }

    /**
     * 保证配置解析出的渠道顺序稳定。
     */
    @Test
    void shouldInitChannelsInConfigOrder() {
        assertEquals(Arrays.asList("EMAIL", "WECOM"), ReflectionTestUtils.getField(service, "channels"));
    }

    /**
     * 未实现渠道不阻塞其他渠道入队。
     */
    @Test
    void shouldIgnoreUnknownChannelWhenEnqueue() {
        ReflectionTestUtils.setField(service, "channelConfig", "EMAIL,UNKNOWN");
        service.initChannels();
        service.enqueueRaw("APPLY_PASS", "a1", 1, 102L, "李四", "通过标题", "通过正文");

        ArgumentCaptor<NotifyOutbox> captor = ArgumentCaptor.forClass(NotifyOutbox.class);
        verify(outboxMapper, times(1)).insert(captor.capture());
        assertEquals("EMAIL", captor.getValue().getChannel());
        assertNotNull(captor.getValue().getCreatedTime());
        assertFalse(captor.getValue().getTitle().isEmpty());
    }
}