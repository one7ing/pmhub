package com.laigeoffer.pmhub.monitor.alert.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 告警渠道发送记录。
 * <p>
 * 每条告警每个通道只保留一行最新状态，持续提醒和失败重试都在原行更新，
 * 避免告警长时间活动导致通知记录无限增长。
 *
 * @author pmhub
 */
@Data
@TableName("mon_alert_notify_record")
public class MonitorAlertNotifyRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 告警记录 ID */
    private Long alertId;

    /** 渠道编码：EMAIL / WECOM */
    private String channelCode;

    /** 渠道中文名 */
    private String channelName;

    /** 最近发送状态：SENT / FAILED / SKIPPED */
    private String status;

    /** 目标摘要，不存邮箱密码或 Webhook key */
    private String targetSummary;

    /** 发送说明或失败原因 */
    private String message;

    /** 连续失败次数 */
    private Integer retryCount;

    /** 最近一次尝试时间 */
    private Date lastAttemptAt;

    /** 最近一次成功发送时间 */
    private Date sentAt;

    /** 下次失败重试时间 */
    private Date nextRetryAt;

    private Date createdAt;

    private Date updatedAt;
}