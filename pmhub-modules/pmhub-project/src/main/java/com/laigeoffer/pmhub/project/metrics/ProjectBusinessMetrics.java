package com.laigeoffer.pmhub.project.metrics;

import com.laigeoffer.pmhub.project.mapper.ProjectMetricsMapper;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 申报业务指标采集。
 * <p>
 * 设计取舍：业务指标<b>没有</b>埋进业务方法里，而是查库做快照。
 * <ul>
 *   <li>零侵入：加指标不用改业务代码，也不怕漏掉某个分支</li>
 *   <li>口径统一：指标数字和后台列表页看到的是同一份数据</li>
 *   <li>代价：最多一个刷新周期的延迟，对看趋势没有影响</li>
 * </ul>
 * <p>
 * 为什么用 Gauge 而不是 Counter：这些量表达的是"当前有多少"，
 * 是状态不是累计事件。Gauge 在 Prometheus 抓取时取当前值。
 * <p>
 * SQL 走 {@link ProjectMetricsMapper}，和其它业务查询一样放在 mapper XML 里。
 * 之前这里是用 JdbcTemplate 直接拼 SQL，好处是少一层，坏处是 SQL 散在 Java 字符串里，
 * 既没法复用，也不在 Mapper 的统一管理范围内，改个表名要全项目搜引号。
 * <p>
 * 为什么不用 @Scheduled 定时刷新：抓取时按需查库 + 60 秒本地缓存，
 * 指标采集不依赖调度器，调度器停掉也不影响监控。
 *
 * @author pmhub
 */
@Component
public class ProjectBusinessMetrics {

    private static final Logger log = LoggerFactory.getLogger(ProjectBusinessMetrics.class);

    /** 本地缓存有效期：Prometheus 15 秒抓一次，这里 60 秒才真正查一次库 */
    private static final long CACHE_MILLIS = 60_000L;

    private final AtomicLong totalTasks = new AtomicLong(0);

    private final AtomicLong createdToday = new AtomicLong(0);

    private final AtomicLong overdueProjects = new AtomicLong(0);

    private final ProjectMetricsMapper metricsMapper;

    private volatile long lastRefreshAt = 0L;

    public ProjectBusinessMetrics(ProjectMetricsMapper metricsMapper, MeterRegistry registry) {
        this.metricsMapper = metricsMapper;
        register(registry);
    }

    private void register(MeterRegistry registry) {
        Gauge.builder("pmhub.task.total", this, ProjectBusinessMetrics::total)
                .description("未删除的材料任务总数")
                .register(registry);
        Gauge.builder("pmhub.task.created.today", this, ProjectBusinessMetrics::createdToday)
                .description("今日新增的材料任务数")
                .register(registry);
        Gauge.builder("pmhub.project.overdue", this, ProjectBusinessMetrics::overdue)
                .description("已过结束时间且未结项、未终止的项目数")
                .register(registry);
    }

    private double total() {
        refreshIfExpired();
        return totalTasks.get();
    }

    private double createdToday() {
        refreshIfExpired();
        return createdToday.get();
    }

    private double overdue() {
        refreshIfExpired();
        return overdueProjects.get();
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
            totalTasks.set(zeroIfNull(metricsMapper.countTasks()));
            createdToday.set(zeroIfNull(metricsMapper.countTasksCreatedToday()));
            overdueProjects.set(zeroIfNull(metricsMapper.countOverdueProjects()));
        } catch (Exception e) {
            // 指标采集失败绝不能影响业务，返回上一次的值就行
            log.warn("[指标] 采集申报业务指标失败: {}", e.getMessage());
        }
    }

    private long zeroIfNull(Long value) {
        return value == null ? 0L : value;
    }
}
