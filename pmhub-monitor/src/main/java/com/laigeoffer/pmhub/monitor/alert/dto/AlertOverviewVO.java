package com.laigeoffer.pmhub.monitor.alert.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 告警看板总览响应。
 * <p>
 * 一次性返回顶部状态、活动摘要、24 小时趋势、服务分布、服务热力、
 * 7 天恢复时长与活动时间线，前端不做二次统计。
 *
 * @author pmhub
 */
@Data
public class AlertOverviewVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 生成时间（yyyy-MM-dd HH:mm:ss） */
    private String generatedAt;

    /** 顶部元信息：开关、规则说明和通知通道状态 */
    private Meta meta = new Meta();

    /** 当前活动告警摘要 */
    private ActiveSummary active = new ActiveSummary();

    /** 近 24 小时告警态势（12 个 2 小时桶） */
    private List<TrendPoint> trend24h = new ArrayList<>();

    /** 近 24 小时各服务新增告警分布 */
    private List<ServiceDistribution> serviceDistribution = new ArrayList<>();

    /** 近 24 小时服务 × 2 小时热力数据 */
    private List<HeatmapRow> heatmap = new ArrayList<>();

    /** 近 7 天恢复时长 */
    private Recovery7d recovery7d = new Recovery7d();

    /** 当前活动告警时间线 */
    private List<TimelineItem> timeline = new ArrayList<>();

    @Data
    public static class Meta implements Serializable {
        private static final long serialVersionUID = 1L;
        /** 告警总开关是否开启 */
        private boolean alertEnabled;
        /** 固定规则数量 */
        private int ruleCount;
        /** 规则说明 */
        private List<RuleMeta> rules = new ArrayList<>();
        /** 通知通道状态 */
        private List<ChannelMeta> channels = new ArrayList<>();
    }

    @Data
    public static class RuleMeta implements Serializable {
        private static final long serialVersionUID = 1L;
        private String code;
        private String name;
        private String level;
        private String threshold;
    }

    @Data
    public static class ChannelMeta implements Serializable {
        private static final long serialVersionUID = 1L;
        private String code;
        private String name;
        private boolean enabled;
        private boolean configured;
        private String lastStatus;
        private String lastMessage;
        private String lastAttemptAt;
    }

    @Data
    public static class ActiveSummary implements Serializable {
        private static final long serialVersionUID = 1L;
        private int total;
        private int urgent;
        private int attention;
        private int unacknowledged;
        private int processing;
    }

    @Data
    public static class TrendPoint implements Serializable {
        private static final long serialVersionUID = 1L;
        private String bucketStart;
        private String label;
        private int urgent;
        private int attention;
    }

    @Data
    public static class ServiceDistribution implements Serializable {
        private static final long serialVersionUID = 1L;
        private String serviceName;
        private String serviceLabel;
        private int urgent;
        private int attention;
        private int total;
    }

    @Data
    public static class HeatmapRow implements Serializable {
        private static final long serialVersionUID = 1L;
        private String serviceName;
        private String serviceLabel;
        private List<Integer> buckets = new ArrayList<>();
        private int total;
    }

    @Data
    public static class Recovery7d implements Serializable {
        private static final long serialVersionUID = 1L;
        private int todayRecovered;
        private List<RecoveryPoint> points = new ArrayList<>();
    }

    @Data
    public static class RecoveryPoint implements Serializable {
        private static final long serialVersionUID = 1L;
        private String date;
        /** 平均恢复分钟；当天没有恢复记录时为 null，前端不画假 0 */
        private Double avgRecoveryMinutes;
        private int recoveredCount;
    }

    @Data
    public static class TimelineItem implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long id;
        /** 告警状态，时间线只包含活动告警，固定为 ACTIVE，供前端判断是否可处理 */
        private String status;
        private String level;
        private String serviceName;
        private String serviceLabel;
        private String targetName;
        private String metricName;
        private String currentValue;
        private String thresholdValue;
        private String triggeredAt;
        private long durationSeconds;
        private String handleStatus;
        private String handlerName;
    }
}