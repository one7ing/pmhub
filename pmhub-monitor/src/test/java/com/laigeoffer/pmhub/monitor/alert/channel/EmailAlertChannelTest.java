package com.laigeoffer.pmhub.monitor.alert.channel;

import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警邮件通道测试：正常发送、配置缺失、非法收件人与发送异常。
 */
class EmailAlertChannelTest {

    private MonitorProperties properties;
    private JavaMailSender mailSender;
    private ObjectProvider<JavaMailSender> mailSenderProvider;
    private EmailAlertChannel channel;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        properties = new MonitorProperties();
        properties.getAlert().setRecipients(Arrays.asList("ops@example.com", "dev@example.com"));
        properties.getAlert().setMailFromName("PmHub监控");
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(invocation ->
                new MimeMessage(Session.getInstance(new Properties())));
        mailSenderProvider = mock(ObjectProvider.class);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        channel = new EmailAlertChannel(mailSenderProvider, properties, "sender@example.com");
    }

    @Test
    @DisplayName("配置完整时合并发送一封邮件并返回成功")
    void shouldSendOneMailToAllRecipients() throws Exception {
        assertTrue(channel.isConfigured());

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.SENT, result.getStatus());
        assertEquals("2 位收件人", result.getTargetSummary());
        org.mockito.ArgumentCaptor<MimeMessage> captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        assertEquals("【PmHub监控告警】系统管理 - 队列水位过高", captor.getValue().getSubject());
        assertEquals(2, captor.getValue().getAllRecipients().length);
    }

    @Test
    @DisplayName("未配置邮件发送器时返回跳过而不是失败")
    void shouldSkipWhenMailSenderMissing() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);

        assertFalse(channel.isConfigured());
        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.SKIPPED, result.getStatus());
        assertTrue(result.getMessage().contains("邮件服务器未配置"));
    }

    @Test
    @DisplayName("未配置发件账号或收件人时返回跳过")
    void shouldSkipWhenUsernameOrRecipientsMissing() {
        EmailAlertChannel noUsername = new EmailAlertChannel(mailSenderProvider, properties, "");
        assertEquals(AlertSendStatus.SKIPPED, noUsername.send(message()).getStatus());
        assertFalse(noUsername.isConfigured());

        properties.getAlert().setRecipients(Collections.emptyList());
        assertFalse(channel.isConfigured());
        AlertSendResult result = channel.send(message());
        assertEquals(AlertSendStatus.SKIPPED, result.getStatus());
        assertTrue(result.getMessage().contains("收件人未配置"));
    }

    @Test
    @DisplayName("存在非法收件邮箱时不发送并返回失败")
    void shouldFailWhenAnyRecipientInvalid() {
        properties.getAlert().setRecipients(Arrays.asList("bad-address", "ops@example.com"));

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("收件邮箱格式不正确"));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("SMTP 发送异常时返回失败原因，不向外抛异常")
    void shouldReturnFailedWhenSmtpThrows() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(MimeMessage.class));

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("邮件发送失败"));
        assertTrue(result.getMessage().contains("smtp down"));
    }

    private AlertMessage message() {
        AlertMessage message = new AlertMessage();
        message.setAlertId(101L);
        message.setLevel("URGENT");
        message.setLevelLabel("紧急");
        message.setServiceName("pmhub-system");
        message.setServiceLabel("系统管理");
        message.setTargetName("任务中心聚合");
        message.setMetricName("队列水位过高");
        message.setCurrentValue("100%（50 / 50）");
        message.setThresholdValue("80%");
        message.setMessage("线程池队列水位达到 100%");
        message.setAdvice("检查任务执行情况");
        message.setOccurredAt(new Date());
        message.setConsoleUrl("http://localhost:8081/monitor/alerts");
        return message;
    }
}