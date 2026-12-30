package com.laigeoffer.pmhub.monitor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 监控聚合层与告警可调参数。
 * <p>
 * 超时、缓存、白名单、告警阈值与通道全部外置到 Nacos（前缀 {@code pmhub.monitor}），
 * 代码里不写死阈值与地址，支持动态刷新。
 *
 * @author pmhub
 */
@Data
@Component
@RefreshScope
@ConfigurationProperties(prefix = "pmhub.monitor")
public class MonitorProperties {

    /** 代理 Actuator 的连接超时（毫秒） */
    private int connectTimeoutMs = 1000;

    /** 代理 Actuator 的读取超时（毫秒） */
    private int readTimeoutMs = 2000;

    /** 总览与服务详情聚合结果本地缓存秒数 */
    private int dashboardCacheSeconds = 5;

    /** 一次聚合并行扇出的整体兜底超时（毫秒） */
    private long aggregateTimeoutMs = 3000L;

    /** 允许被监控的服务清单；instanceKey 必须命中此清单，禁止前端传入任意 host:port */
    private List<String> serviceWhitelist = Arrays.asList(
            "pmhub-gateway",
            "pmhub-auth",
            "pmhub-system",
            "pmhub-project",
            "pmhub-workflow",
            "pmhub-monitor"
    );

    /** 监控告警配置。 */
    private Alert alert = new Alert();

    @Data
    public static class Alert {

        /** 总开关；关闭后不评估、不建新告警、不发通知，已有活动告警保留原状。 */
        private boolean enabled = true;

        /** 启用的通知通道编码，按顺序发送。 */
        private List<String> channels = new ArrayList<>(Arrays.asList("EMAIL", "WECOM"));

        /** 告警收件邮箱；为空时邮件通道视为未配置。 */
        private List<String> recipients = new ArrayList<>();

        /** 同一活动告警仍异常时的重复提醒间隔（分钟）。 */
        private int silenceMinutes = 30;

        /** 堆使用率阈值（百分比）。 */
        private double heapThreshold = 85D;

        /** 堆使用率连续达到阈值的评估次数。 */
        private int heapConsecutiveTimes = 2;

        /** 业务线程池队列水位阈值（百分比）。 */
        private double queueThreshold = 80D;

        /** 拒绝次数增长告警在最近一次增长后无新增的自动恢复等待分钟数。 */
        private int rejectionQuietMinutes = 5;

        /** 已恢复告警历史保留天数，超期每日清理。 */
        private int historyRetainDays = 30;

        /** 监控中心告警看板地址，用于通知正文中的处理入口。 */
        private String consoleBaseUrl = "http://localhost:8081/monitor/alerts";

        /** 告警邮件发件人显示名，实际发件地址仍使用 spring.mail.username。 */
        private String mailFromName = "PmHub监控";

        /** 企业微信告警群机器人配置。 */
        private Wecom wecom = new Wecom();
    }

    @Data
    public static class Wecom {

        /** 群机器人 Webhook；留空时企业微信通道视为未配置。 */
        private String webhook;

        /** 机器人最小发送间隔（毫秒），避免触发每分钟 20 条限流。 */
        private long minIntervalMs = 3000L;

        /** HTTP 连接超时（毫秒）。 */
        private int connectTimeoutMs = 3000;

        /** HTTP 读取超时（毫秒）。 */
        private int readTimeoutMs = 5000;
    }
}