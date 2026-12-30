package com.laigeoffer.pmhub.workflow.notify.channel;

import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 邮件渠道模板测试：验证 OA 风格 HTML 与纯文本结构、转义和链接开关。
 */
class EmailNotifyChannelTest {

    /** 被测邮件渠道 */
    private EmailNotifyChannel channel;

    /**
     * 构造渠道并注入本地详情链接模板。
     */
    @BeforeEach
    void setUp() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        channel = new EmailNotifyChannel(provider);
        ReflectionTestUtils.setField(channel, "linkTemplate",
                "http://localhost:8081/apply/{bizId}");
    }

    /**
     * 待办通知 HTML 应输出品牌栏、标题、正文、链接和对应页脚提示，并转义正文中的 HTML 字符。
     */
    @Test
    void buildHtmlShouldRenderOaTemplateAndEscapeContent() {
        NotifyOutbox msg = buildMessage("APPLY_TODO");

        String html = ReflectionTestUtils.invokeMethod(channel, "buildHtml", msg);

        assertNotNull(html);
        assertTrue(html.contains("PMHub 项目管理平台"));
        assertTrue(html.contains("width=\"600\""));
        assertTrue(html.contains("【待办】有一份项目申报待您审核"));
        assertTrue(html.contains("赵磊，您好："));
        assertTrue(html.contains("项目申报【测试项目】&lt;b&gt;内容&lt;/b&gt;"));
        assertTrue(html.contains("href=\"http://localhost:8081/apply/apply-1\""));
        assertTrue(html.contains("查看详情"));
        assertTrue(html.contains("如需处理审批事项，请登录系统查看。"));
        assertFalse(html.contains("border-radius"));
    }

    /**
     * 未配置链接模板时不输出查看详情链接。
     */
    @Test
    void buildHtmlShouldOmitLinkWhenTemplateBlank() {
        ReflectionTestUtils.setField(channel, "linkTemplate", "");
        NotifyOutbox msg = buildMessage("APPLY_PASS");

        String html = ReflectionTestUtils.invokeMethod(channel, "buildHtml", msg);

        assertNotNull(html);
        assertFalse(html.contains("查看详情"));
        assertTrue(html.contains("如需查看申报进度，请登录系统查看。"));
    }

    /**
     * 驳回通知纯文本应包含标题、正文、链接和重新提交提示。
     */
    @Test
    void buildPlainTextShouldContainRejectHint() {
        NotifyOutbox msg = buildMessage("APPLY_REJECT");

        String text = ReflectionTestUtils.invokeMethod(channel, "buildPlainText", msg);

        assertNotNull(text);
        assertTrue(text.contains("【驳回】您的项目申报被驳回"));
        assertTrue(text.contains("项目申报【测试项目】<b>内容</b>"));
        assertTrue(text.contains("查看详情：http://localhost:8081/apply/apply-1"));
        assertTrue(text.contains("修改申报内容后，请重新提交审批。"));
    }

    /**
     * 构造测试用发件箱消息。
     *
     * @param bizType 业务类型
     * @return 发件箱消息
     */
    private NotifyOutbox buildMessage(String bizType) {
        NotifyOutbox msg = new NotifyOutbox();
        msg.setId(1L);
        msg.setBizId("apply-1");
        msg.setBizType(bizType);
        msg.setReceiverName("赵磊");
        msg.setReceiverAddr("zhaolei@example.com");
        if ("APPLY_TODO".equals(bizType)) {
            msg.setTitle("【待办】有一份项目申报待您审核");
        } else if ("APPLY_PASS".equals(bizType)) {
            msg.setTitle("【通过】您的项目申报已通过");
        } else {
            msg.setTitle("【驳回】您的项目申报被驳回");
        }
        msg.setContent("项目申报【测试项目】<b>内容</b>，请及时处理。");
        return msg;
    }
}