package com.laigeoffer.pmhub.monitor.alert;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertChannel;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertChannelRegistry;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertNotifyRecord;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertDetailVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertHistoryVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertOverviewVO;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 告警看板查询与处理服务。
 * <p>
 * 负责总览统计、历史分页、详情聚合和认领处理。统计口径全部在后端计算，
 * 前端只按响应字段渲染；时间分桶按服务器本地时区（Asia/Shanghai）处理。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonitorAlertQueryService {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final String RANGE_24H = "24h";
    private static final String RANGE_7D = "7d";
    private static final String RANGE_30D = "30d";

    private static final String LEVEL_URGENT = "URGENT";
    private static final String LEVEL_ATTENTION = "ATTENTION";

    private static final String HANDLE_UNACKNOWLEDGED = "UNACKNOWLEDGED";
    private static final String HANDLE_PROCESSING = "PROCESSING";
    private static final String HANDLE_RECOVERED = "RECOVERED";

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RECOVERED = "RECOVERED";

    private static final int TREND_BUCKETS = 12;
    private static final int BUCKET_HOURS = 2;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int RECOVERY_DAYS = 7;

    private static final Map<String, String> SERVICE_DISPLAY_NAMES = new HashMap<>();

    static {
        SERVICE_DISPLAY_NAMES.put("pmhub-gateway", "网关");
        SERVICE_DISPLAY_NAMES.put("pmhub-auth", "认证服务");
        SERVICE_DISPLAY_NAMES.put("pmhub-system", "系统管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-project", "项目管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-workflow", "审批流程");
        SERVICE_DISPLAY_NAMES.put("pmhub-monitor", "监控服务");
    }

    private final MonitorAlertRecordMapper recordMapper;
    private final MonitorAlertNotifyRecordMapper notifyMapper;
    private final AlertChannelRegistry channelRegistry;
    private final MonitorProperties properties;

    /**
     * 查询告警看板总览数据。
     *
     * @return 总览响应
     */
    public AlertOverviewVO overview() {
        Date now = new Date();
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime nowLocal = LocalDateTime.ofInstant(now.toInstant(), zone);
        // 12 个 2 小时桶按整点对齐，最后一个桶是当前正在经过的 2 小时时段
        LocalDateTime blockStart = nowLocal.truncatedTo(ChronoUnit.HOURS)
                .withHour((nowLocal.getHour() / BUCKET_HOURS) * BUCKET_HOURS);
        LocalDateTime windowStart = blockStart.minusHours((long) (TREND_BUCKETS - 1) * BUCKET_HOURS);
        Date startTime = Date.from(windowStart.atZone(zone).toInstant());

        AlertOverviewVO vo = new AlertOverviewVO();
        vo.setGeneratedAt(formatTime(now));
        vo.setMeta(buildMeta());
        vo.setActive(buildActiveSummary());
        vo.setTrend24h(buildTrend(windowStart, startTime, now));
        vo.setServiceDistribution(buildServiceDistribution(startTime, now));
        vo.setHeatmap(buildHeatmap(startTime, now));
        vo.setRecovery7d(buildRecovery7d(nowLocal, zone));
        vo.setTimeline(buildTimeline(now));
        return vo;
    }

    /**
     * 历史告警分页查询。
     *
     * @param range        时间范围：24h / 7d / 30d，默认 7d
     * @param startTime    自定义开始时间，与 endTime 同时生效时优先于 range
     * @param endTime      自定义结束时间
     * @param level        级别：URGENT / ATTENTION，空为全部
     * @param serviceName  服务名，空为全部
     * @param handleStatus 处理状态，空为全部
     * @param pageNum      页码，从 1 开始
     * @param pageSize     每页条数，默认 20，上限 100
     * @return 分页结果
     */
    public AlertHistoryVO history(String range, String startTime, String endTime,
                                  String level, String serviceName, String handleStatus,
                                  Integer pageNum, Integer pageSize) {
        Date now = new Date();
        ZoneId zone = ZoneId.systemDefault();
        Date start;
        Date end;
        boolean hasCustomStart = StringUtils.isNotBlank(startTime);
        boolean hasCustomEnd = StringUtils.isNotBlank(endTime);
        if (hasCustomStart || hasCustomEnd) {
            // 自定义时间必须成对出现，避免出现只限一侧导致查询范围意外放大
            if (!hasCustomStart || !hasCustomEnd) {
                throw new IllegalArgumentException("自定义时间范围需同时提供开始和结束时间");
            }
            start = parseDateTime(startTime, false, zone);
            end = parseDateTime(endTime, true, zone);
            if (start.after(end)) {
                throw new IllegalArgumentException("开始时间不能晚于结束时间");
            }
        } else {
            String normalizedRange = StringUtils.isBlank(range)
                    ? RANGE_7D : range.trim().toLowerCase(Locale.ROOT);
            LocalDateTime nowLocal = LocalDateTime.ofInstant(now.toInstant(), zone);
            LocalDateTime startLocal;
            switch (normalizedRange) {
                case RANGE_24H:
                    startLocal = nowLocal.minusHours(24);
                    break;
                case RANGE_7D:
                    startLocal = nowLocal.minusDays(7);
                    break;
                case RANGE_30D:
                    startLocal = nowLocal.minusDays(30);
                    break;
                default:
                    throw new IllegalArgumentException("时间范围参数不合法，仅支持 24h / 7d / 30d");
            }
            start = Date.from(startLocal.atZone(zone).toInstant());
            end = now;
        }

        String normalizedLevel = normalizeOptionalEnum(level, "告警级别参数不合法", LEVEL_URGENT, LEVEL_ATTENTION);
        String normalizedHandleStatus = normalizeOptionalEnum(handleStatus, "处理状态参数不合法",
                HANDLE_UNACKNOWLEDGED, HANDLE_PROCESSING, HANDLE_RECOVERED);
        String normalizedService = StringUtils.isBlank(serviceName) ? null : serviceName.trim();
        if (normalizedService != null && normalizedService.length() > 64) {
            throw new IllegalArgumentException("服务名参数过长");
        }
        int safePageNum = pageNum == null ? 1 : pageNum;
        if (safePageNum < 1) {
            throw new IllegalArgumentException("页码必须大于 0");
        }
        int safePageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (safePageSize < 1 || safePageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页条数必须在 1 到 " + MAX_PAGE_SIZE + " 之间");
        }

        long total = recordMapper.countHistory(start, end, normalizedLevel, normalizedService, normalizedHandleStatus);
        if (total <= 0) {
            return new AlertHistoryVO(new ArrayList<>(), 0L);
        }
        long offsetLong = (long) (safePageNum - 1) * safePageSize;
        int offset = offsetLong > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) offsetLong;
        List<MonitorAlertRecord> records = recordMapper.selectHistoryPage(start, end, normalizedLevel,
                normalizedService, normalizedHandleStatus, offset, safePageSize);
        return new AlertHistoryVO(buildDetailList(records), total);
    }

    /**
     * 查询告警详情（含各通道最近通知记录）。
     *
     * @param id 告警 ID
     * @return 详情
     */
    public AlertDetailVO detail(Long id) {
        validateId(id);
        MonitorAlertRecord record = recordMapper.selectById(id);
        if (record == null) {
            throw new IllegalArgumentException("告警记录不存在");
        }
        List<MonitorAlertNotifyRecord> notifications = notifyMapper.selectByAlertId(id);
        return toDetailVO(record, notifications);
    }

    /**
     * 认领处理一条未确认的活动告警。
     *
     * @param id          告警 ID
     * @param handlerId   当前登录用户 ID
     * @param handlerName 当前登录用户展示名
     * @return 处理后的最新详情
     */
    public AlertDetailVO handle(Long id, Long handlerId, String handlerName) {
        validateId(id);
        MonitorAlertRecord record = recordMapper.selectById(id);
        if (record == null) {
            throw new IllegalArgumentException("告警记录不存在");
        }
        checkHandleable(record);
        String name = StringUtils.isBlank(handlerName) ? "管理员" : handlerName.trim();
        Date now = new Date();
        // 条件更新保证两个管理员同时点击时只有一个能认领成功
        int updated = recordMapper.markProcessing(id, handlerId, name, now);
        if (updated == 0) {
            MonitorAlertRecord latest = recordMapper.selectById(id);
            if (latest == null) {
                throw new IllegalArgumentException("告警记录不存在");
            }
            checkHandleable(latest);
            throw new IllegalArgumentException("该告警状态已变化，请刷新后重试");
        }
        return detail(id);
    }

    // ===== 总览构造 =====

    /** 顶部 meta：开关、4 条固定规则和通道状态，不返回任何凭据。 */
    private AlertOverviewVO.Meta buildMeta() {
        MonitorProperties.Alert config = properties.getAlert();
        boolean enabled = config != null && config.isEnabled();
        AlertOverviewVO.Meta meta = new AlertOverviewVO.Meta();
        meta.setAlertEnabled(enabled);
        meta.setRuleCount(4);
        meta.setRules(buildRuleMetas(config));
        meta.setChannels(buildChannelMetas(config));
        return meta;
    }

    /** 规则说明直接按当前配置生成阈值文案，保证页面和生效阈值一致。 */
    private List<AlertOverviewVO.RuleMeta> buildRuleMetas(MonitorProperties.Alert config) {
        double heapThreshold = config == null ? 85D : config.getHeapThreshold();
        int heapConsecutive = config == null ? 2 : Math.max(1, config.getHeapConsecutiveTimes());
        double queueThreshold = config == null ? 80D : config.getQueueThreshold();
        List<AlertOverviewVO.RuleMeta> rules = new ArrayList<>();
        rules.add(ruleMeta("instance-offline", "实例离线或健康检查失败", "URGENT", "连续 2 轮"));
        rules.add(ruleMeta("heap-high", "堆内存使用率过高", "ATTENTION",
                "≥" + formatThreshold(heapThreshold) + "% · 连续 " + heapConsecutive + " 轮"));
        rules.add(ruleMeta("pool-queue-high", "线程池队列水位过高", "ATTENTION/URGENT",
                "≥" + formatThreshold(queueThreshold) + "% · 100% 升紧急"));
        rules.add(ruleMeta("pool-rejection-growth", "线程池拒绝次数增长", "ATTENTION", "较上轮增长即触发"));
        return rules;
    }

    private AlertOverviewVO.RuleMeta ruleMeta(String code, String name, String level, String threshold) {
        AlertOverviewVO.RuleMeta rule = new AlertOverviewVO.RuleMeta();
        rule.setCode(code);
        rule.setName(name);
        rule.setLevel(level);
        rule.setThreshold(threshold);
        return rule;
    }

    /** 通道状态：先按配置顺序输出启用渠道，再补充已注册但未启用的渠道。 */
    private List<AlertOverviewVO.ChannelMeta> buildChannelMetas(MonitorProperties.Alert config) {
        List<String> enabledCodes = new ArrayList<>();
        if (config != null && config.getChannels() != null) {
            Set<String> seen = new HashSet<>();
            for (String code : config.getChannels()) {
                if (StringUtils.isNotBlank(code)) {
                    String normalized = code.trim().toUpperCase(Locale.ROOT);
                    if (seen.add(normalized)) {
                        enabledCodes.add(normalized);
                    }
                }
            }
        }
        List<AlertChannel> allChannels = channelRegistry == null
                ? Collections.emptyList() : channelRegistry.all();
        List<AlertChannel> ordered = new ArrayList<>();
        Set<String> added = new HashSet<>();
        for (String code : enabledCodes) {
            AlertChannel channel = channelRegistry == null ? null : channelRegistry.get(code);
            if (channel != null && added.add(channel.code().toUpperCase(Locale.ROOT))) {
                ordered.add(channel);
            }
        }
        for (AlertChannel channel : allChannels) {
            if (channel != null && added.add(channel.code().toUpperCase(Locale.ROOT))) {
                ordered.add(channel);
            }
        }

        Map<String, MonitorAlertNotifyRecord> latestByChannel = new HashMap<>();
        List<MonitorAlertNotifyRecord> latestList = notifyMapper.selectLatestPerChannel();
        if (latestList != null) {
            for (MonitorAlertNotifyRecord record : latestList) {
                if (record != null && record.getChannelCode() != null) {
                    latestByChannel.put(record.getChannelCode().toUpperCase(Locale.ROOT), record);
                }
            }
        }

        List<AlertOverviewVO.ChannelMeta> result = new ArrayList<>();
        for (AlertChannel channel : ordered) {
            String code = channel.code().toUpperCase(Locale.ROOT);
            AlertOverviewVO.ChannelMeta item = new AlertOverviewVO.ChannelMeta();
            item.setCode(code);
            item.setName(channel.displayName());
            item.setEnabled(enabledCodes.contains(code));
            item.setConfigured(channel.isConfigured());
            MonitorAlertNotifyRecord latest = latestByChannel.get(code);
            if (latest != null) {
                item.setLastStatus(latest.getStatus());
                item.setLastMessage(latest.getMessage());
                item.setLastAttemptAt(formatTime(latest.getLastAttemptAt()));
            }
            result.add(item);
        }
        return result;
    }

    private AlertOverviewVO.ActiveSummary buildActiveSummary() {
        AlertOverviewVO.ActiveSummary summary = new AlertOverviewVO.ActiveSummary();
        Map<String, Object> row = recordMapper.selectActiveSummary();
        summary.setTotal(intValue(row, "total"));
        summary.setUrgent(intValue(row, "urgent"));
        summary.setAttention(intValue(row, "attention"));
        summary.setUnacknowledged(intValue(row, "unacknowledged"));
        summary.setProcessing(intValue(row, "processing"));
        return summary;
    }

    private List<AlertOverviewVO.TrendPoint> buildTrend(LocalDateTime windowStart, Date startTime, Date endTime) {
        List<AlertOverviewVO.TrendPoint> points = new ArrayList<>();
        for (int i = 0; i < TREND_BUCKETS; i++) {
            LocalDateTime bucketStart = windowStart.plusHours((long) i * BUCKET_HOURS);
            AlertOverviewVO.TrendPoint point = new AlertOverviewVO.TrendPoint();
            point.setBucketStart(formatTime(bucketStart.atZone(ZoneId.systemDefault()).toInstant()));
            point.setLabel(i == TREND_BUCKETS - 1 ? "现在" : bucketStart.getHour() + "时");
            points.add(point);
        }
        List<Map<String, Object>> rows = recordMapper.selectTrendBuckets(startTime, endTime);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                int index = intValue(row, "bucketIndex");
                if (index < 0 || index >= TREND_BUCKETS) {
                    continue;
                }
                String triggerLevel = stringValue(row, "triggerLevel");
                int total = intValue(row, "total");
                AlertOverviewVO.TrendPoint point = points.get(index);
                if (LEVEL_URGENT.equalsIgnoreCase(triggerLevel)) {
                    point.setUrgent(point.getUrgent() + total);
                } else if (LEVEL_ATTENTION.equalsIgnoreCase(triggerLevel)) {
                    point.setAttention(point.getAttention() + total);
                }
            }
        }
        return points;
    }

    private List<AlertOverviewVO.ServiceDistribution> buildServiceDistribution(Date startTime, Date endTime) {
        List<AlertOverviewVO.ServiceDistribution> list = new ArrayList<>();
        List<Map<String, Object>> rows = recordMapper.selectServiceDistribution(startTime, endTime);
        if (rows == null) {
            return list;
        }
        for (Map<String, Object> row : rows) {
            String serviceName = stringValue(row, "serviceName");
            int total = intValue(row, "total");
            if (total <= 0) {
                continue;
            }
            AlertOverviewVO.ServiceDistribution item = new AlertOverviewVO.ServiceDistribution();
            item.setServiceName(serviceName);
            item.setServiceLabel(resolveServiceLabel(serviceName, stringValue(row, "serviceLabel")));
            item.setUrgent(intValue(row, "urgent"));
            item.setAttention(intValue(row, "attention"));
            item.setTotal(total);
            list.add(item);
        }
        list.sort(Comparator.comparingInt(AlertOverviewVO.ServiceDistribution::getTotal).reversed()
                .thenComparing(AlertOverviewVO.ServiceDistribution::getServiceName,
                        Comparator.nullsLast(String::compareTo)));
        return list;
    }

    private List<AlertOverviewVO.HeatmapRow> buildHeatmap(Date startTime, Date endTime) {
        Map<String, AlertOverviewVO.HeatmapRow> rowMap = new LinkedHashMap<>();
        List<Map<String, Object>> rows = recordMapper.selectServiceHeatmap(startTime, endTime);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String serviceName = stringValue(row, "serviceName");
                int index = intValue(row, "bucketIndex");
                int total = intValue(row, "total");
                if (index < 0 || index >= TREND_BUCKETS || total <= 0) {
                    continue;
                }
                String key = serviceName == null ? "" : serviceName;
                AlertOverviewVO.HeatmapRow heatmapRow = rowMap.get(key);
                if (heatmapRow == null) {
                    heatmapRow = new AlertOverviewVO.HeatmapRow();
                    heatmapRow.setServiceName(serviceName);
                    heatmapRow.setServiceLabel(resolveServiceLabel(serviceName, stringValue(row, "serviceLabel")));
                    List<Integer> buckets = new ArrayList<>(Collections.nCopies(TREND_BUCKETS, 0));
                    heatmapRow.setBuckets(buckets);
                    rowMap.put(key, heatmapRow);
                }
                heatmapRow.getBuckets().set(index, heatmapRow.getBuckets().get(index) + total);
                heatmapRow.setTotal(heatmapRow.getTotal() + total);
            }
        }
        List<AlertOverviewVO.HeatmapRow> list = new ArrayList<>(rowMap.values());
        list.sort(Comparator.comparingInt(AlertOverviewVO.HeatmapRow::getTotal).reversed()
                .thenComparing(AlertOverviewVO.HeatmapRow::getServiceName,
                        Comparator.nullsLast(String::compareTo)));
        return list;
    }

    private AlertOverviewVO.Recovery7d buildRecovery7d(LocalDateTime nowLocal, ZoneId zone) {
        AlertOverviewVO.Recovery7d recovery = new AlertOverviewVO.Recovery7d();
        LocalDate today = nowLocal.toLocalDate();
        LocalDate firstDay = today.minusDays(RECOVERY_DAYS - 1);
        Date startTime = Date.from(firstDay.atStartOfDay(zone).toInstant());

        Map<String, Map<String, Object>> rowByDate = new HashMap<>();
        List<Map<String, Object>> rows = recordMapper.selectRecoveryByDay(startTime);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String date = stringValue(row, "recoverDate");
                if (StringUtils.isNotBlank(date)) {
                    rowByDate.put(date, row);
                }
            }
        }
        List<AlertOverviewVO.RecoveryPoint> points = new ArrayList<>();
        for (int i = 0; i < RECOVERY_DAYS; i++) {
            LocalDate day = firstDay.plusDays(i);
            AlertOverviewVO.RecoveryPoint point = new AlertOverviewVO.RecoveryPoint();
            point.setDate(day.format(DATE_FORMATTER));
            Map<String, Object> row = rowByDate.get(point.getDate());
            if (row != null) {
                int count = intValue(row, "recoveredCount");
                point.setRecoveredCount(count);
                Double avgSeconds = doubleValue(row, "avgDurationSeconds");
                if (count > 0 && avgSeconds != null) {
                    // 保留 1 位小数，无恢复记录保持 null 由前端显示空态
                    point.setAvgRecoveryMinutes(Math.round(avgSeconds / 60.0 * 10.0) / 10.0);
                }
            }
            if (day.equals(today) && row != null) {
                recovery.setTodayRecovered(intValue(row, "recoveredCount"));
            }
            points.add(point);
        }
        recovery.setPoints(points);
        return recovery;
    }

    private List<AlertOverviewVO.TimelineItem> buildTimeline(Date now) {
        List<AlertOverviewVO.TimelineItem> timeline = new ArrayList<>();
        List<MonitorAlertRecord> activeList = recordMapper.selectActiveList();
        if (activeList == null) {
            return timeline;
        }
        for (MonitorAlertRecord record : activeList) {
            if (record == null || !STATUS_ACTIVE.equals(record.getStatus())) {
                continue;
            }
            AlertOverviewVO.TimelineItem item = new AlertOverviewVO.TimelineItem();
            item.setId(record.getId());
            item.setStatus(record.getStatus());
            item.setLevel(record.getLevel());
            item.setServiceName(record.getServiceName());
            item.setServiceLabel(resolveServiceLabel(record.getServiceName(), record.getServiceLabel()));
            item.setTargetName(record.getTargetName());
            item.setMetricName(record.getMetricName());
            item.setCurrentValue(record.getCurrentValue());
            item.setThresholdValue(record.getThresholdValue());
            item.setTriggeredAt(formatTime(record.getTriggeredAt()));
            item.setDurationSeconds(resolveDurationSeconds(record, now));
            item.setHandleStatus(record.getHandleStatus());
            item.setHandlerName(record.getHandlerName());
            timeline.add(item);
        }
        return timeline;
    }

    // ===== 详情与历史行构造 =====

    private List<AlertDetailVO> buildDetailList(List<MonitorAlertRecord> records) {
        if (records == null || records.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> ids = new ArrayList<>();
        for (MonitorAlertRecord record : records) {
            if (record != null && record.getId() != null) {
                ids.add(record.getId());
            }
        }
        Map<Long, List<MonitorAlertNotifyRecord>> notifyMap = new HashMap<>();
        if (!ids.isEmpty()) {
            List<MonitorAlertNotifyRecord> notifications = notifyMapper.selectByAlertIds(ids);
            if (notifications != null) {
                for (MonitorAlertNotifyRecord notification : notifications) {
                    if (notification != null && notification.getAlertId() != null) {
                        notifyMap.computeIfAbsent(notification.getAlertId(), k -> new ArrayList<>())
                                .add(notification);
                    }
                }
            }
        }
        List<AlertDetailVO> result = new ArrayList<>();
        for (MonitorAlertRecord record : records) {
            if (record == null) {
                continue;
            }
            result.add(toDetailVO(record, notifyMap.get(record.getId())));
        }
        return result;
    }

    private AlertDetailVO toDetailVO(MonitorAlertRecord record, List<MonitorAlertNotifyRecord> notifications) {
        AlertDetailVO vo = new AlertDetailVO();
        vo.setId(record.getId());
        vo.setLevel(record.getLevel());
        vo.setTriggerLevel(record.getTriggerLevel());
        vo.setSourceType(record.getSourceType());
        vo.setMetricCode(record.getMetricCode());
        vo.setMetricName(record.getMetricName());
        vo.setServiceName(record.getServiceName());
        vo.setServiceLabel(resolveServiceLabel(record.getServiceName(), record.getServiceLabel()));
        vo.setInstanceKey(record.getInstanceKey());
        vo.setPoolBeanName(record.getPoolBeanName());
        vo.setPoolBusinessName(record.getPoolBusinessName());
        vo.setTargetName(record.getTargetName());
        vo.setCurrentValue(record.getCurrentValue());
        vo.setThresholdValue(record.getThresholdValue());
        vo.setMessage(record.getMessage());
        vo.setAdvice(record.getAdvice());
        vo.setStatus(record.getStatus());
        vo.setHandleStatus(record.getHandleStatus());
        vo.setHandlerName(record.getHandlerName());
        vo.setHandledAt(record.getHandledAt());
        vo.setTriggeredAt(record.getTriggeredAt());
        vo.setLastSeenAt(record.getLastSeenAt());
        vo.setRecoveredAt(record.getRecoveredAt());
        vo.setDurationSeconds(resolveDurationSeconds(record, new Date()));
        List<AlertDetailVO.NotificationItem> items = new ArrayList<>();
        if (notifications != null) {
            List<MonitorAlertNotifyRecord> sorted = new ArrayList<>(notifications);
            sorted.sort(Comparator.comparingInt((MonitorAlertNotifyRecord n) ->
                    channelOrder(n.getChannelCode())).thenComparing(MonitorAlertNotifyRecord::getId,
                    Comparator.nullsLast(Long::compareTo)));
            for (MonitorAlertNotifyRecord notification : sorted) {
                AlertDetailVO.NotificationItem item = new AlertDetailVO.NotificationItem();
                item.setChannelCode(notification.getChannelCode());
                item.setChannelName(notification.getChannelName());
                item.setStatus(notification.getStatus());
                item.setTargetSummary(notification.getTargetSummary());
                item.setMessage(notification.getMessage());
                item.setRetryCount(notification.getRetryCount());
                item.setLastAttemptAt(notification.getLastAttemptAt());
                item.setSentAt(notification.getSentAt());
                item.setNextRetryAt(notification.getNextRetryAt());
                items.add(item);
            }
        }
        vo.setNotifications(items);
        return vo;
    }

    private int channelOrder(String channelCode) {
        if ("EMAIL".equalsIgnoreCase(channelCode)) {
            return 0;
        }
        if ("WECOM".equalsIgnoreCase(channelCode)) {
            return 1;
        }
        return 2;
    }

    // ===== 处理校验与参数解析 =====

    private void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("告警ID不合法");
        }
    }

    private void checkHandleable(MonitorAlertRecord record) {
        if (STATUS_RECOVERED.equals(record.getStatus()) || HANDLE_RECOVERED.equals(record.getHandleStatus())) {
            throw new IllegalArgumentException("该告警已恢复，无需处理");
        }
        if (HANDLE_PROCESSING.equals(record.getHandleStatus())) {
            String handler = StringUtils.isBlank(record.getHandlerName()) ? "其他用户" : record.getHandlerName();
            throw new IllegalArgumentException("该告警已由 " + handler + " 处理中，无需重复处理");
        }
        if (!STATUS_ACTIVE.equals(record.getStatus())
                || !HANDLE_UNACKNOWLEDGED.equals(record.getHandleStatus())) {
            throw new IllegalArgumentException("该告警当前状态不支持处理");
        }
    }

    private String normalizeOptionalEnum(String value, String errorMessage, String... allowedValues) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (String allowed : allowedValues) {
            if (allowed.equals(normalized)) {
                return normalized;
            }
        }
        throw new IllegalArgumentException(errorMessage);
    }

    private Date parseDateTime(String value, boolean endOfDay, ZoneId zone) {
        String text = value.trim().replace('T', ' ');
        try {
            if (text.length() == 10) {
                LocalDate date = LocalDate.parse(text, DATE_FORMATTER);
                LocalDateTime dateTime = endOfDay
                        ? date.atTime(23, 59, 59) : date.atStartOfDay();
                return Date.from(dateTime.atZone(zone).toInstant());
            }
            LocalDateTime dateTime = LocalDateTime.parse(text, TIME_FORMATTER);
            return Date.from(dateTime.atZone(zone).toInstant());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("时间格式不正确，应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private long resolveDurationSeconds(MonitorAlertRecord record, Date now) {
        if (record.getDurationSeconds() != null) {
            return record.getDurationSeconds();
        }
        if (STATUS_RECOVERED.equals(record.getStatus()) && record.getRecoveredAt() != null
                && record.getTriggeredAt() != null) {
            return Math.max(0L, (record.getRecoveredAt().getTime() - record.getTriggeredAt().getTime()) / 1000L);
        }
        if (record.getTriggeredAt() == null) {
            return 0L;
        }
        return Math.max(0L, (now.getTime() - record.getTriggeredAt().getTime()) / 1000L);
    }

    private String resolveServiceLabel(String serviceName, String fallbackLabel) {
        if (StringUtils.isNotBlank(fallbackLabel)) {
            return fallbackLabel;
        }
        if (serviceName == null) {
            return "未知服务";
        }
        return SERVICE_DISPLAY_NAMES.getOrDefault(serviceName, serviceName);
    }

    private String formatThreshold(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private String formatTime(Date date) {
        if (date == null) {
            return null;
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault()).format(TIME_FORMATTER);
    }

    private String formatTime(java.time.Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault()).format(TIME_FORMATTER);
    }

    // ===== Map 取值兼容辅助（MySQL 别名大小写不敏感） =====

    private Object mapValue(Map<String, Object> row, String... keys) {
        if (row == null) {
            return null;
        }
        for (String key : keys) {
            if (row.containsKey(key)) {
                return row.get(key);
            }
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private int intValue(Map<String, Object> row, String... keys) {
        Object value = mapValue(row, keys);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private double doubleValue(Map<String, Object> row, String... keys) {
        Object value = mapValue(row, keys);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value != null) {
            try {
                return Double.parseDouble(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return 0D;
            }
        }
        return 0D;
    }

    private String stringValue(Map<String, Object> row, String... keys) {
        Object value = mapValue(row, keys);
        return value == null ? null : String.valueOf(value);
    }
}