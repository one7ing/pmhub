package com.laigeoffer.pmhub.monitor.alert.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 监控告警企业微信群机器人通道。
 * <p>
 * 向配置的 Webhook 发送 markdown 消息；同一通道内做最小发送间隔控制，
 * 避免触发群机器人每分钟 20 条限流。Webhook 中带 key，日志与失败信息中
 * 不输出完整地址。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class WeComAlertChannel implements AlertChannel {

    /** 渠道编码 */
    public static final String CODE = "WECOM";

    /** markdown 正文最大字符数，留足余量避免超过企业微信 4096 字节限制 */
    private static final int CONTENT_MAX_CHARS = 1000;

    /** 失败原因展示最大长度 */
    private static final int ERROR_MAX_LEN = 200;

    private final MonitorProperties properties;

    private final ObjectMapper objectMapper;

    /** 限速状态，锁内等待让并发发送串行排队 */
    private final Object rateLock = new Object();

    /** 上次发送时间戳（毫秒） */
    private long lastSendAt = 0L;

    public WeComAlertChannel(MonitorProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public String displayName() {
        return "企业微信通知";
    }

    @Override
    public boolean isConfigured() {
        String webhook = resolvedWebhook();
        return StringUtils.isNotBlank(webhook) && webhook.startsWith("http");
    }

    @Override
    public AlertSendResult send(AlertMessage message) {
        Date attemptedAt = new Date();
        String webhook = resolvedWebhook();
        if (!isConfigured()) {
            return AlertSendResult.skipped("企业微信 Webhook 未配置", "告警群机器人", attemptedAt);
        }
        try {
            // 发送前按配置的最小间隔排队
            acquirePermit();
            String content = buildMarkdown(message);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("msgtype", "markdown");
            payload.put("markdown", Collections.singletonMap("content", content));
            String body = objectMapper.writeValueAsString(payload);

            int connectTimeoutMs = readWecom().getConnectTimeoutMs();
            int readTimeoutMs = readWecom().getReadTimeoutMs();
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(Math.max(1, connectTimeoutMs)))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhook))
                    .timeout(Duration.ofMillis(Math.max(1, readTimeoutMs)))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                String reason = "企业微信 HTTP " + response.statusCode() + "："
                        + sanitize(response.body(), webhook);
                log.warn("[monitor-alert][WECOM] 告警 {} 发送失败: {}", message.getAlertId(), reason);
                return AlertSendResult.failed(reason, "告警群机器人", new Date());
            }
            JsonNode result;
            try {
                result = objectMapper.readTree(response.body());
            } catch (Exception e) {
                String reason = "企业微信响应解析失败：" + sanitize(response.body(), webhook);
                log.warn("[monitor-alert][WECOM] 告警 {} 发送失败: {}", message.getAlertId(), reason);
                return AlertSendResult.failed(reason, "告警群机器人", new Date());
            }
            int errcode = result.path("errcode").asInt(-1);
            if (errcode != 0) {
                String errmsg = result.path("errmsg").asText("");
                String reason = sanitize("企业微信返回错误 errcode=" + errcode + "，errmsg=" + errmsg, webhook);
                log.warn("[monitor-alert][WECOM] 告警 {} 发送失败: {}", message.getAlertId(), reason);
                return AlertSendResult.failed(reason, "告警群机器人", new Date());
            }
            log.info("[monitor-alert][WECOM] 告警 {} 企业微信消息发送成功", message.getAlertId());
            return AlertSendResult.sent("企业微信消息已发送", "告警群机器人", new Date());
        } catch (Exception e) {
            String reason = sanitize(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), webhook);
            log.warn("[monitor-alert][WECOM] 告警 {} 发送失败: {}", message.getAlertId(), reason);
            return AlertSendResult.failed("企业微信发送失败：" + reason, "告警群机器人", new Date());
        }
    }

    /** 读取 Webhook 配置并去空白。 */
    private String resolvedWebhook() {
        if (properties == null || properties.getAlert() == null || properties.getAlert().getWecom() == null) {
            return null;
        }
        String webhook = properties.getAlert().getWecom().getWebhook();
        return webhook == null ? null : webhook.trim();
    }

    /** 读取企微配置，避免空指针。 */
    private MonitorProperties.Wecom readWecom() {
        if (properties == null || properties.getAlert() == null || properties.getAlert().getWecom() == null) {
            return new MonitorProperties.Wecom();
        }
        return properties.getAlert().getWecom();
    }

    /**
     * 控制同一机器人发送间隔。
     * <p>
     * 在锁内等待并更新时间戳，保证并发调用会排成一队，而不是同时计算时间后一起发送。
     */
    private void acquirePermit() {
        long minIntervalMs = readWecom().getMinIntervalMs();
        if (minIntervalMs <= 0) {
            return;
        }
        synchronized (rateLock) {
            long wait = lastSendAt + minIntervalMs - System.currentTimeMillis();
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("发送被中断", e);
                }
            }
            lastSendAt = System.currentTimeMillis();
        }
    }

    /** 组装企业微信 markdown，正文不超过 1000 字并保留处理入口链接。 */
    private String buildMarkdown(AlertMessage message) {
        String levelColor = "URGENT".equalsIgnoreCase(message.getLevel()) ? "warning" : "comment";
        StringBuilder body = new StringBuilder(512);
        body.append("> <font color=\"").append(levelColor).append("\">【")
                .append(escapeInline(levelLabel(message))).append("】</font> ")
                .append(escapeInline(serviceAndTarget(message))).append('\n');
        body.append("> 告警指标：").append(escapeInline(safe(message.getMetricName()))).append('\n');
        body.append("> 当前情况：").append(escapeInline(safe(message.getCurrentValue()))).append('\n');
        body.append("> 告警阈值：").append(escapeInline(safe(message.getThresholdValue()))).append('\n');
        body.append("> 发生时间：").append(formatTime(message.getOccurredAt())).append('\n');
        if (StringUtils.isNotBlank(message.getMessage())) {
            body.append("> 告警说明：").append(escapeInline(message.getMessage())).append('\n');
        }
        body.append("> 处理建议：").append(escapeInline(safe(message.getAdvice())));

        String title = "### 【PmHub监控告警】" + escapeInline(safe(message.getMetricName())) + "\n";
        String link = StringUtils.isBlank(message.getConsoleUrl())
                ? "" : "\n[查看告警看板](" + message.getConsoleUrl().trim() + ")";
        // 预留标题和链接长度，只截断中间正文，避免入口链接被截掉
        int bodyBudget = Math.max(50, CONTENT_MAX_CHARS - title.length() - link.length());
        String bodyText = truncate(body.toString(), bodyBudget);
        return title + bodyText + link;
    }

    /** 服务与对象组合展示。 */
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

    /** 转义会破坏 markdown 结构的字符。 */
    private String escapeInline(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\r", " ")
                .replace("\n", " ")
                .replace("[", "［")
                .replace("]", "］")
                .replace("(", "（")
                .replace(")", "）");
    }

    /** 去掉 webhook，防止错误信息或日志泄露机器人 key。 */
    private String sanitize(String text, String webhook) {
        if (text == null) {
            return "无响应";
        }
        String value = text;
        if (StringUtils.isNotBlank(webhook)) {
            value = value.replace(webhook, "***");
            // 若响应或异常信息单独回显了 key 的值，也替换为掩码
            int keyIndex = webhook.indexOf("key=");
            if (keyIndex >= 0) {
                String keyValue = webhook.substring(keyIndex + 4);
                int amp = keyValue.indexOf('&');
                if (amp >= 0) {
                    keyValue = keyValue.substring(0, amp);
                }
                if (StringUtils.isNotBlank(keyValue)) {
                    value = value.replace(keyValue, "***");
                }
            }
        }
        // 文本中带有 key=... 形式时同样脱敏
        value = value.replaceAll("(?i)key=[^&\\s]+", "key=***");
        value = value.replace('\r', ' ').replace('\n', ' ');
        return truncate(value, ERROR_MAX_LEN);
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

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…";
    }
}