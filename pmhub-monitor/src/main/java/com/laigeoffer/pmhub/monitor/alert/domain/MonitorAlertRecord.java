package com.laigeoffer.pmhub.monitor.alert.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 监控告警记录。
 * <p>
 * 一条记录代表一次从触发到恢复的生命周期；活动态用 {@code activeKey} 唯一去重，
 * 恢复后置空并保留历史，供看板趋势、分布和恢复时长统计。
 *
 * @author pmhub
 */
@Data
@TableName("mon_alert_record")
public class MonitorAlertRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则+服务/实例/线程池唯一键 */
    private String alertKey;

    /** 活动态去重键：活动时等于 alertKey，恢复后为 null */
    private String activeKey;

    /** 当前级别：URGENT / ATTENTION */
    private String level;

    /** 首次触发级别，用于 24 小时统计 */
    private String triggerLevel;

    /** 来源类型：SERVICE / HEAP / THREAD_POOL */
    private String sourceType;

    /** 规则编码 */
    private String metricCode;

    /** 规则中文名 */
    private String metricName;

    /** 服务名 */
    private String serviceName;

    /** 服务中文名 */
    private String serviceLabel;

    /** 实例定位键 */
    private String instanceKey;

    /** 线程池 Bean 名 */
    private String poolBeanName;

    /** 线程池业务名 */
    private String poolBusinessName;

    /** 告警对象展示名 */
    private String targetName;

    /** 当前值文案 */
    private String currentValue;

    /** 阈值文案 */
    private String thresholdValue;

    /** 告警说明 */
    private String message;

    /** 处理建议 */
    private String advice;

    /** 状态：ACTIVE / RECOVERED */
    private String status;

    /** 处理状态：UNACKNOWLEDGED / PROCESSING / RECOVERED */
    private String handleStatus;

    /** 处理人用户 ID */
    private Long handlerId;

    /** 处理人姓名 */
    private String handlerName;

    /** 点击处理时间 */
    private Date handledAt;

    /** 首次触发时间 */
    private Date triggeredAt;

    /** 最近一次条件命中时间 */
    private Date lastSeenAt;

    /** 自动恢复时间 */
    private Date recoveredAt;

    /** 持续秒数 */
    private Long durationSeconds;

    private Date createdAt;

    private Date updatedAt;
}