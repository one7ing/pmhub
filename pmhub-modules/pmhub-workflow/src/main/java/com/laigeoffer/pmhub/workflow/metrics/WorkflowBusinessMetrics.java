package com.laigeoffer.pmhub.workflow.metrics;

import com.laigeoffer.pmhub.workflow.mapper.WorkflowMetricsMapper;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 审批业务指标采集。
 * <p>
 * 直接查审批节点表，不经过 Service ——
 * 只是几个 count 和 min，没必要为它把整个审批链路拉进监控。
 * <p>
 * 两个指标配合看：
 * <ul>
 *   <li>待办总数：现在堆了多少事没批</li>
 *   <li>最老待办已等待秒数：这些事里最久的一条等了多久</li>
 * </ul>
 * 只看待办数会漏掉"只有 3 条但等了 10 天"这种情况，
 * 而后者才是真正卡住业务的。这一条能翻译成领导听得懂的话：
 * "有三个申请在校级终审压了十天"。
 * <p>
 * 表从 ACT_RU_TASK 换成 pmhub_approval_node 之后，口径也跟着变清晰了：
 * Flowable 的运行时表里还混着流程定义相关的行，
 * 现在只认 status = 0（待审）的节点，就是真正的待办。
 * <p>
 * SQL 走 {@link WorkflowMetricsMapper}，写在 mapper XML 里，
 * 不再用 JdbcTemplate 把 SQL 拼在 Java 字符串里。
 *
 * @author pmhub
 */
@Component
public class WorkflowBusinessMetrics {

    private static final Logger log = LoggerFactory.getLogger(WorkflowBusinessMetrics.class);

    private static final long CACHE_MILLIS = 60_000L;

    /** 待办总数 */
    private final AtomicLong pendingTasks = new AtomicLong(0);

    /** 最老待办的等待秒数 */
    private final AtomicLong oldestPendingSeconds = new AtomicLong(0);

    /** 审批通过后待投递到项目服务的落地任务数（自动重试中） */
    private final AtomicLong landingDispatchPending = new AtomicLong(0);

    /** 投递失败、已转人工处理的落地任务数 */
    private final AtomicLong landingDispatchFailed = new AtomicLong(0);

    /** 申报单总量 */
    private final AtomicLong totalApplies = new AtomicLong(0);

    /** 今日新增申报单量 */
    private final AtomicLong createdTodayApplies = new AtomicLong(0);

    /** 最老一条待发通知的等待秒数 */
    private final AtomicLong outboxOldestSeconds = new AtomicLong(0);

    /** 按渠道分组，所以用 MultiGauge 而不是固定几个 Gauge */
    private final MultiGauge outboxGauge;

    private final WorkflowMetricsMapper metricsMapper;

    private volatile long lastRefreshAt = 0L;

    public WorkflowBusinessMetrics(WorkflowMetricsMapper metricsMapper, MeterRegistry registry) {
        this.metricsMapper = metricsMapper;
        this.outboxGauge = MultiGauge.builder("pmhub.notify.outbox")
                .description("发件箱积压：按渠道和状态分组，pending=待发送自动重试中，failed=已转人工")
                .register(registry);
        register(registry);
    }

    private void register(MeterRegistry registry) {
        Gauge.builder("pmhub.approval.pending", this, WorkflowBusinessMetrics::pending)
                .description("当前未处理的审批待办总数")
                .register(registry);
        Gauge.builder("pmhub.approval.oldest.seconds", this, WorkflowBusinessMetrics::oldestSeconds)
                .description("最老一条待办已等待的秒数，反映审批是否卡住")
                .register(registry);
        // 这两个是跨服务失败的温度计：
        // pending 长期不为 0，说明 project 一直没恢复；
        // failed 只要大于 0 就必须有人来看，因为自动重试已经放弃了
        Gauge.builder("pmhub.landing.dispatch.pending", this, WorkflowBusinessMetrics::dispatchPending)
                .description("审批已通过、等待投递到项目服务的落地任务数")
                .register(registry);
        Gauge.builder("pmhub.landing.dispatch.failed", this, WorkflowBusinessMetrics::dispatchFailed)
                .description("落地任务投递失败、已转人工处理的单子数")
                .register(registry);
        // 申报量放在 workflow 而不是 project：pmhub_apply 这张表归 workflow 管，
        // 让 project 跨库去数别人的表，等于把服务边界拆了。
        Gauge.builder("pmhub.application.total", this, WorkflowBusinessMetrics::applyTotal)
                .description("未删除的申报单总数")
                .register(registry);
        Gauge.builder("pmhub.application.created.today", this, WorkflowBusinessMetrics::applyCreatedToday)
                .description("今日新增的申报单数")
                .register(registry);
        // 积压条数看不出"只有 1 条但卡了 3 天"，和待办那张图同一个道理
        Gauge.builder("pmhub.notify.outbox.oldest.seconds", this, WorkflowBusinessMetrics::outboxOldest)
                .description("最老一条待发通知已等待的秒数，反映通知渠道是否长期不可用")
                .register(registry);
    }

    private double outboxOldest() {
        refreshIfExpired();
        return outboxOldestSeconds.get();
    }

    private double pending() {
        refreshIfExpired();
        return pendingTasks.get();
    }

    private double oldestSeconds() {
        refreshIfExpired();
        return oldestPendingSeconds.get();
    }

    private double dispatchPending() {
        refreshIfExpired();
        return landingDispatchPending.get();
    }

    private double dispatchFailed() {
        refreshIfExpired();
        return landingDispatchFailed.get();
    }

    private double applyTotal() {
        refreshIfExpired();
        return totalApplies.get();
    }

    private double applyCreatedToday() {
        refreshIfExpired();
        return createdTodayApplies.get();
    }

    private void refreshIfExpired() {
        long now = System.currentTimeMillis();
        if (now - lastRefreshAt < CACHE_MILLIS) {
            return;
        }
        synchronized (this) {
            if (now - lastRefreshAt < CACHE_MILLIS) {
                return;
            }
            lastRefreshAt = now;
            doRefresh();
        }
    }

    private void doRefresh() {
        try {
            pendingTasks.set(zeroIfNull(metricsMapper.countPendingNodes()));

            Date oldest = metricsMapper.minPendingNodeCreatedTime();
            if (oldest == null) {
                oldestPendingSeconds.set(0L);
            } else {
                long seconds = (System.currentTimeMillis() - oldest.getTime()) / 1000L;
                oldestPendingSeconds.set(Math.max(0L, seconds));
            }
            // 落地投递缺口：审批通过到任务送达 project 服务之间有多少积压
            landingDispatchPending.set(zeroIfNull(metricsMapper.countLandingDispatchPending()));
            landingDispatchFailed.set(zeroIfNull(metricsMapper.countLandingDispatchFailed()));
            // 申报量：这是领导唯一会主动问的数字，必须和列表页对得上
            totalApplies.set(zeroIfNull(metricsMapper.countApplies()));
            createdTodayApplies.set(zeroIfNull(metricsMapper.countAppliesCreatedToday()));
            refreshOutbox();
        } catch (Exception e) {
            // 表不存在或库连不上都走这里，指标保持上一次的值
            log.warn("[指标] 采集审批业务指标失败: {}", e.getMessage());
        }
    }

    /**
     * 发件箱积压。单独 try 是因为它用的是另一张表：
     * 如果未来通知表被挪走或改名，不该连累审批指标一起变成静态值。
     */
    private void refreshOutbox() {
        List<MultiGauge.Row<?>> rows = new ArrayList<>();
        try {
            List<Map<String, Object>> list = metricsMapper.countOutboxByChannelAndStatus();
            if (list != null) {
                for (Map<String, Object> item : list) {
                    String channel = String.valueOf(item.get("channel"));
                    // 数据库里是 0/2，指标上用可读的名字，Grafana 里不用再翻译
                    String status = String.valueOf(item.get("status"));
                    String label = "0".equals(status) ? "pending" : "failed";
                    long count = ((Number) item.get("cnt")).longValue();
                    rows.add(MultiGauge.Row.of(Tags.of("channel", channel, "status", label), count));
                }
            }
            // 没有积压时 rows 为空，必须显式覆盖，否则指标会一直停在上一次的数值上
            outboxGauge.register(rows, true);

            Date oldest = metricsMapper.minOutboxPendingCreatedTime();
            if (oldest == null) {
                outboxOldestSeconds.set(0L);
            } else {
                long seconds = (System.currentTimeMillis() - oldest.getTime()) / 1000L;
                outboxOldestSeconds.set(Math.max(0L, seconds));
            }
        } catch (Exception e) {
            log.warn("[指标] 采集发件箱指标失败: {}", e.getMessage());
        }
    }

    private long zeroIfNull(Long value) {
        return value == null ? 0L : value;
    }
}
