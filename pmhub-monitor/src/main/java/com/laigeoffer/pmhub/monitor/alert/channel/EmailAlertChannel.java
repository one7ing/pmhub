package com.laigeoffer.pmhub.monitor.alert.channel;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 监控告警邮件通道。
 * <p>
 * monitor 直接通过 SMTP 发送，不经过审批通知发件箱；多个收件人合并为一封邮件，
 * 避免出现部分成功、部分失败难以判定的中间状态。未配置 SMTP 或收件人时返回
 * {@code SKIPPED}，不会影响其他通知通道。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class EmailAlertChannel implements AlertChannel {

    /** 渠道编码 */
    public static final String CODE = "EMAIL";

    /** 收件地址最大长度，RFC 5321 规定邮箱总长不超过 254 */
    private static final int ADDR_MAX_LEN = 254;

    /** 邮件主题最大长度，避免部分服务端拒收超长 header */
    private static final int SUBJECT_MAX_LEN = 120;

    /** 失败原因展示最大长度 */
    private static final int ERROR_MAX_LEN = 200;

    /** JavaMailSender 用 ObjectProvider 获取：未配置 spring.mail.host 时容器里没有该 Bean */
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    /** 监控配置，动态读取告警收件人与发件人显示名 */
    private final MonitorProperties properties;

    /** SMTP 认证账号，实际发件地址必须使用它 */
    private final String mailUsername;

    public EmailAlertChannel(ObjectProvider<JavaMailSender> mailSenderProvider,
                             MonitorProperties properties,
                             @Value("${spring.mail.username:}") String mailUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
        this.mailUsername = mailUsername;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public String displayName() {
        return "邮件通知";
    }

    @Override
    public boolean isConfigured() {
        // 三个必要条件：邮件发送器、发件账号、至少一个非空收件人
        return mailSenderProvider.getIfAvailable() != null
                && StringUtils.isNotBlank(mailUsername)
                && !resolveRecipients().isEmpty();
    }

    @Override
    public AlertSendResult send(AlertMessage message) {
        Date attemptedAt = new Date();
        String targetSummary = targetSummary();
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        // 配置缺失按跳过处理，不计失败重试，补齐配置后下一轮评估自动发送
        if (sender == null) {
            return AlertSendResult.skipped("邮件服务器未配置（缺少 spring.mail.host）", targetSummary, attemptedAt);
        }
        if (StringUtils.isBlank(mailUsername)) {
            return AlertSendResult.skipped("发件邮箱未配置（缺少 spring.mail.username）", targetSummary, attemptedAt);
        }
        List<String> recipients = resolveRecipients();
        if (recipients.isEmpty()) {
            return AlertSendResult.skipped("告警收件人未配置", targetSummary, attemptedAt);
        }
        // 多个收件人逐个校验，存在非法地址时整封不发，避免部分成功无法统计
        List<String> invalid = new ArrayList<>();
        for (String recipient : recipients) {
            if (!isEmailUsable(recipient)) {
                invalid.add(maskAddr(recipient));
            }
        }
        if (!invalid.isEmpty()) {
            return AlertSendResult.failed("收件邮箱格式不正确：" + String.join("、", invalid),
                    targetSummary, attemptedAt);
        }
        try {
            MimeMessage mime = sender.createMimeMessage();
            // true 表示 multipart 邮件，用于同时提供纯文本和 HTML 两种正文
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setFrom(buildFrom());
            helper.setTo(recipients.toArray(new String[0]));
            helper.setSubject(buildSubject(message));
            // 纯文本在前、HTML 在后：支持 HTML 的客户端优先渲染 HTML，否则退回纯文本
            helper.setText(buildPlainText(message), buildHtml(message));
            helper.setSentDate(attemptedAt);
            sender.send(mime);
            log.info("[monitor-alert][EMAIL] 告警 {} 邮件发送成功，收件人数 {}", message.getAlertId(), recipients.size());
            return AlertSendResult.sent("告警邮件已发送", recipients.size() + " 位收件人", new Date());
        } catch (Exception e) {
            String reason = sanitizeError(e);
            log.warn("[monitor-alert][EMAIL] 告警 {} 邮件发送失败: {}", message.getAlertId(), reason);
            return AlertSendResult.failed("邮件发送失败：" + reason, targetSummary, new Date());
        }
    }

    /** 读取并过滤空白收件人，保持配置顺序。 */
    private List<String> resolveRecipients() {
        List<String> result = new ArrayList<>();
        if (properties == null || properties.getAlert() == null || properties.getAlert().getRecipients() == null) {
            return result;
        }
        for (String item : properties.getAlert().getRecipients()) {
            if (StringUtils.isNotBlank(item)) {
                result.add(item.trim());
            }
        }
        return result;
    }

    /** 目标摘要只记录收件人数，不把具体邮箱写入通知记录。 */
    private String targetSummary() {
        int count = resolveRecipients().size();
        return count > 0 ? count + " 位收件人" : "未配置收件人";
    }

    /**
     * 轻量邮箱格式校验。
     * <p>
     * 只拦截明显非法的格式（缺少 @、多个 @、域名无点、超长），
     * 不写严格正则，避免误伤合法地址；真伪交给 SMTP 服务端判断。
     */
    private boolean isEmailUsable(String address) {
        if (StringUtils.isBlank(address)) {
            return false;
        }
        String value = address.trim();
        if (value.length() > ADDR_MAX_LEN) {
            return false;
        }
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@') || at == value.length() - 1) {
            return false;
        }
        String domain = value.substring(at + 1);
        return domain.indexOf('.') > 0 && !domain.startsWith(".") && !domain.endsWith(".");
    }

    /** 构造带 UTF-8 显示名的发件人，中文显示名必须显式指定编码。 */
    private InternetAddress buildFrom() throws Exception {
        String fromName = properties.getAlert() == null ? null : properties.getAlert().getMailFromName();
        if (StringUtils.isBlank(fromName)) {
            return new InternetAddress(mailUsername.trim());
        }
        return new InternetAddress(mailUsername.trim(), fromName.trim(), "UTF-8");
    }

    /** 主题格式：{@code 【PmHub监控告警】{服务} - {告警项}}。 */
    private String buildSubject(AlertMessage message) {
        String service = StringUtils.isNotBlank(message.getServiceLabel())
                ? message.getServiceLabel() : message.getServiceName();
        String subject = "【PmHub监控告警】" + safe(service) + " - " + safe(message.getMetricName());
        return truncate(subject, SUBJECT_MAX_LEN);
    }

    /** 纯文本正文，保证不支持 HTML 的客户端也能完整看到告警要素。 */
    private String buildPlainText(AlertMessage message) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("【").append(levelLabel(message)).append("】")
                .append(safe(message.getMetricName())).append('\n');
        sb.append("服务与对象：").append(serviceAndTarget(message)).append('\n');
        sb.append("当前情况：").append(safe(message.getCurrentValue())).append('\n');
        sb.append("告警阈值：").append(safe(message.getThresholdValue())).append('\n');
        sb.append("发生时间：").append(formatTime(message.getOccurredAt())).append('\n');
        if (StringUtils.isNotBlank(message.getMessage())) {
            sb.append("告警说明：").append(message.getMessage()).append('\n');
        }
        if (StringUtils.isNotBlank(message.getAdvice())) {
            sb.append("处理建议：").append(message.getAdvice()).append('\n');
        }
        if (StringUtils.isNotBlank(message.getConsoleUrl())) {
            sb.append("处理入口：").append(message.getConsoleUrl()).append('\n');
        }
        sb.append("\n此邮件由 PMHub 监控中心自动发送，请勿直接回复。\n");
        return sb.toString();
    }

    /** HTML 正文，使用克制的内部系统表格样式，不使用渐变、彩色胶囊等装饰。 */
    private String buildHtml(AlertMessage message) {
        String levelColor = "URGENT".equalsIgnoreCase(message.getLevel()) ? "#c0392b" : "#b45309";
        StringBuilder sb = new StringBuilder(1800);
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                .append("style=\"margin:0;padding:0;border-collapse:collapse;background-color:#ffffff;\">");
        sb.append("<tr><td align=\"center\">");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"600\" ")
                .append("style=\"width:600px;max-width:600px;border-collapse:collapse;background-color:#ffffff;")
                .append("font-family:-apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Microsoft YaHei',sans-serif;\">");
        // 顶部品牌栏：只保留系统名和告警类型
        sb.append("<tr><td style=\"padding:18px 0 14px;border-bottom:1px solid #e5e7eb;\">")
                .append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" style=\"border-collapse:collapse;\"><tr>")
                .append("<td style=\"font-size:14px;font-weight:700;color:#2f5fb3;line-height:20px;\">PMHub 监控中心</td>")
                .append("<td align=\"right\" style=\"font-size:12px;color:#999999;line-height:20px;\">监控告警</td>")
                .append("</tr></table></td></tr>");
        // 标题与级别
        sb.append("<tr><td style=\"padding:22px 0 4px;\">")
                .append("<div style=\"font-size:17px;font-weight:600;color:#222222;line-height:26px;\">")
                .append(escapeHtml(safe(message.getMetricName()))).append("</div>")
                .append("<div style=\"margin-top:8px;font-size:13px;font-weight:600;color:")
                .append(levelColor).append(";line-height:20px;\">【").append(escapeHtml(levelLabel(message))).append("】</div>")
                .append("</td></tr>");
        // 核心信息行
        sb.append("<tr><td style=\"padding:16px 0 0;\">")
                .append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                .append("style=\"border-collapse:collapse;font-size:14px;line-height:24px;color:#333333;\">");
        appendHtmlRow(sb, "服务与对象", serviceAndTarget(message));
        appendHtmlRow(sb, "当前情况", message.getCurrentValue());
        appendHtmlRow(sb, "告警阈值", message.getThresholdValue());
        appendHtmlRow(sb, "发生时间", formatTime(message.getOccurredAt()));
        if (StringUtils.isNotBlank(message.getMessage())) {
            appendHtmlRow(sb, "告警说明", message.getMessage());
        }
        if (StringUtils.isNotBlank(message.getAdvice())) {
            appendHtmlRow(sb, "处理建议", message.getAdvice());
        }
        sb.append("</table></td></tr>");
        // 处理入口只放普通链接，不放大按钮
        if (StringUtils.isNotBlank(message.getConsoleUrl())) {
            sb.append("<tr><td style=\"padding:18px 0 22px;\"><a href=\"")
                    .append(escapeHtml(message.getConsoleUrl()))
                    .append("\" style=\"font-size:14px;color:#2f5fb3;line-height:22px;text-decoration:underline;\">查看告警看板</a></td></tr>");
        }
        // 页脚说明
        sb.append("<tr><td style=\"padding:16px 0 22px;border-top:1px solid #e5e7eb;font-size:12px;line-height:20px;color:#999999;\">")
                .append("此邮件由 PMHub 监控中心自动发送，请勿直接回复。</td></tr>");
        sb.append("</table></td></tr></table>");
        return sb.toString();
    }

    /** 追加一行“标签 + 值”的 HTML 表格行。 */
    private void appendHtmlRow(StringBuilder sb, String label, String value) {
        sb.append("<tr>")
                .append("<td width=\"96\" valign=\"top\" style=\"padding:4px 0;color:#777777;\">")
                .append(escapeHtml(label)).append("</td>")
                .append("<td valign=\"top\" style=\"padding:4px 0;color:#333333;\">")
                .append(escapeHtml(safe(value))).append("</td>")
                .append("</tr>");
    }

    /** 服务中文名（或服务名）与告警对象组合展示。 */
    private String serviceAndTarget(AlertMessage message) {
        String service = StringUtils.isNotBlank(message.getServiceLabel())
                ? message.getServiceLabel() : message.getServiceName();
        if (StringUtils.isBlank(message.getTargetName())) {
            return safe(service);
        }
        return safe(service) + " · " + message.getTargetName();
    }

    /** 级别中文名，未知级别兜底为“关注”。 */
    private String levelLabel(AlertMessage message) {
        if (StringUtils.isNotBlank(message.getLevelLabel())) {
            return message.getLevelLabel();
        }
        return "URGENT".equalsIgnoreCase(message.getLevel()) ? "紧急" : "关注";
    }

    /** 脱敏邮箱地址，仅用于错误提示和日志。 */
    private String maskAddr(String addr) {
        if (StringUtils.isBlank(addr)) {
            return "***";
        }
        int at = addr.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? addr.substring(at) : "");
        }
        return addr.charAt(0) + "***" + addr.substring(at);
    }

    /** 失败原因截断并去掉换行，避免撑破通知记录和日志。 */
    private String sanitizeError(Exception e) {
        String message = e.getMessage();
        if (StringUtils.isBlank(message)) {
            message = e.getClass().getSimpleName();
        }
        message = message.replace('\r', ' ').replace('\n', ' ');
        return truncate(message, ERROR_MAX_LEN);
    }

    private String formatTime(Date date) {
        if (date == null) {
            return "-";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
    }

    private String safe(String value) {
        return value == null ? "-" : value;
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…";
    }
}