package com.laigeoffer.pmhub.workflow.notify.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 企业微信群机器人渠道。
 * <p>
 * <b>为什么选群机器人而不是自建应用：</b>
 * 自建应用能发给指定的人（要 corpid/corpsecret/agentid + 可信 IP），
 * 但审批通知只需要"让相关人看到"，不需要精确到人——群机器人拿一个 Webhook 就能发，
 * 零认证、零公网回调，代价是<b>只能发不能收</b>。
 * 要做"群里回复同意就审批通过"才需要自建应用，那是另一个量级的事。
 * <p>
 * <b>它和邮件渠道最大的区别：不需要收件地址。</b>
 * 消息固定发到一个群，receiverId 只用来在正文里标明"这条是发给谁的"。
 * 所以 {@link #requiresAddress()} 返回 false，{@link #addressUsable(String)} 恒为 true，
 * 否则接收人没填邮箱就会被发件箱判成"无地址"直接跳过。
 * <p>
 * <b>限流是必须的：</b>企业微信单个机器人上限 20 条/分钟，超了返回 45009。
 * 发件箱一轮最多捞 30 条并发发送，不控速的话很容易自己把自己打限流。
 * 这里用"两次发送之间至少间隔 min-interval-ms"的简单做法，
 * 不引第三方的 RateLimiter——只有 20/分钟这个需求，不值得多一个依赖。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class WeComNotifyChannel implements NotifyChannel {

    /** 渠道编码。配置里写 WECOM 就走这个 */
    public static final String CODE = "WECOM";

    /** 企业微信 markdown 单条上限 4096 字节，中文按 3 字节算，留足余量 */
    private static final int CONTENT_MAX_CHARS = 1000;

    /** 业务类型 → 标题颜色。warning 是橙色，info 是绿色 */
    private static final String COLOR_TODO = "warning";
    private static final String COLOR_REJECT = "warning";
    private static final String COLOR_PASS = "info";
    private static final String COLOR_DEFAULT = "comment";

    /**
     * 群机器人 Webhook 地址，形如
     * {@code https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxxx}。
     * <p>
     * 留空表示没配置：此时渠道虽然被启用，但每条消息都会抛异常并在发件箱里留下
     * "webhook 未配置"的原因，不会静默丢失。
     */
    @Value("${pmhub.notify.outbox.wecom.webhook:}")
    private String webhook;

    /**
     * 详情页链接模板，用 {@code {bizId}} 占位申请单 id。
     * 留空则消息里不带链接（比如本地起的前端地址，填了也点不开）。
     */
    @Value("${pmhub.notify.outbox.wecom.link-template:}")
    private String linkTemplate;

    /** 两次发送的最小间隔（毫秒）。默认 3000 = 20 条/分钟，正好卡在限流线下 */
    @Value("${pmhub.notify.outbox.wecom.min-interval-ms:3000}")
    private long minIntervalMs;

    @Value("${pmhub.notify.outbox.wecom.connect-timeout-ms:3000}")
    private long connectTimeoutMs;

    @Value("${pmhub.notify.outbox.wecom.read-timeout-ms:5000}")
    private long readTimeoutMs;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpClient httpClient;

    /** 限速状态。锁内 sleep 是故意的：让并发线程排队，而不是各自算一个时间点一起撞上去 */
    private final Object rateLock = new Object();

    private long lastSendAt = 0L;

    @PostConstruct
    void init() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        if (StringUtils.isBlank(webhook)) {
            // 注意别写成"渠道已启用"：渠道可以被注册但不在 channels 列表里，
            // 那句会让人误以为线上在发却没收到消息
            log.warn("[通知-WECOM] {} 为空：该渠道一旦被启用，消息都会因发送失败反复重试，"
                    + "启用前请先配置 Webhook", "pmhub.notify.outbox.wecom.webhook");
        } else {
            // Webhook 里带 key，等同于密码，日志只打域名不打完整地址
            log.info("[通知-WECOM] 群机器人渠道已就绪");
        }
    }

    @Override
    public String code() {
        return CODE;
    }

    /** 群机器人发到固定群，和接收人无关 */
    @Override
    public boolean requiresAddress() {
        return false;
    }

    /** 既然不需要地址，这里恒为 true。返回 false 会让消息被标记跳过，连试都不试 */
    @Override
    public boolean addressUsable(String addr) {
        return true;
    }

    @Override
    public void send(NotifyOutbox msg) throws Exception {
        if (StringUtils.isBlank(webhook)) {
            throw new IllegalStateException(
                    "企业微信 Webhook 未配置，请设置 pmhub.notify.outbox.wecom.webhook");
        }

        acquirePermit();

        String content = buildMarkdown(msg);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("msgtype", "markdown");
        payload.put("markdown", java.util.Collections.singletonMap("content", content));
        String body = objectMapper.writeValueAsString(payload);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webhook))
                .timeout(Duration.ofMillis(readTimeoutMs))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() != 200) {
            // HTTP 层就挂了，通常是网络问题或代理拦截，可以重试
            throw new IllegalStateException("企业微信 HTTP " + response.statusCode()
                    + "：" + truncate(response.body(), 200));
        }

        // 企业微信的坑：HTTP 200 不代表成功，业务错误在 errcode 里
        Map<?, ?> result = objectMapper.readValue(response.body(), Map.class);
        Object errcode = result.get("errcode");
        if (errcode == null || !"0".equals(String.valueOf(errcode))) {
            String errmsg = String.valueOf(result.get("errmsg"));
            // 45009 = 超过发送频率，属于可重试；93000 = Webhook 无效，重试也没用，
            // 但接口约定只有"抛异常"一种失败表达，统一抛，错误信息里写清楚方便人工判断
            throw new IllegalStateException("企业微信返回错误 errcode=" + errcode + "，errmsg=" + errmsg);
        }

        log.info("[通知-WECOM] 发送成功 id={} receiver={}",
                msg.getId(), msg.getReceiverName());
    }

    /**
     * 组装 markdown。
     * <p>
     * 用 markdown 而不是纯文本，是因为它支持粗体、引用和颜色标记，
     * 群里刷屏时"待办"和"通过"能一眼区分——纯文本所有消息长得一样。
     * <p>
     * 注意企业微信的 markdown 只支持有限的语法：标题、粗体、引用、链接、font 颜色，
     * 不支持表格和图片，颜色也只有 info/comment/warning 三个值。
     */
    private String buildMarkdown(NotifyOutbox msg) {
        StringBuilder sb = new StringBuilder(256);

        String title = StringUtils.isBlank(msg.getTitle()) ? "通知" : msg.getTitle();
        sb.append("### ").append(escapeInline(title)).append('\n');

        String color = colorOf(msg.getBizType());
        if (StringUtils.isNotBlank(msg.getReceiverName())) {
            sb.append("> <font color=\"").append(color).append("\">")
                    .append(escapeInline(msg.getReceiverName()))
                    .append("</font>，您有一条新通知\n");
        }

        String content = msg.getContent();
        if (StringUtils.isNotBlank(content)) {
            sb.append("> ").append(truncate(content, CONTENT_MAX_CHARS).replace("\n", "\n> "));
            sb.append('\n');
        }

        String link = buildLink(msg);
        if (StringUtils.isNotBlank(link)) {
            sb.append("\n[查看详情](").append(link).append(')');
        }
        return sb.toString();
    }

    private String colorOf(String bizType) {
        if (bizType == null) {
            return COLOR_DEFAULT;
        }
        switch (bizType) {
            case "APPLY_TODO":
                return COLOR_TODO;
            case "APPLY_REJECT":
                return COLOR_REJECT;
            case "APPLY_PASS":
                return COLOR_PASS;
            default:
                return COLOR_DEFAULT;
        }
    }

    private String buildLink(NotifyOutbox msg) {
        if (StringUtils.isBlank(linkTemplate) || StringUtils.isBlank(msg.getBizId())) {
            return null;
        }
        return linkTemplate.replace("{bizId}", msg.getBizId());
    }

    /**
     * 控制发送节奏。
     * <p>
     * 在锁里 sleep 看起来粗暴，但这是最简单可靠的"串行 + 间隔"实现：
     * 线程进来先看距离上次发送够不够 minIntervalMs，不够就等，等完把时间戳更新掉。
     * 并发进来的线程会被这把锁排成一队，不会出现三十个线程同时打同一个 Webhook。
     */
    private void acquirePermit() {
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
                    // 中断说明服务在关闭，这次发送让上层按失败处理，下次再来
                    throw new IllegalStateException("发送被中断", e);
                }
            }
            lastSendAt = System.currentTimeMillis();
        }
    }

    /**
     * 转义会破坏 markdown 结构的字符。
     * <p>
     * 只处理标题里的：内容里带 # 会被当成标题，带 []() 会被当成链接。
     * 正文整段包在引用里，影响小，不做处理。
     */
    private String escapeInline(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("[", "［").replace("]", "］").replace("(", "（").replace(")", "）");
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "…";
    }
}
