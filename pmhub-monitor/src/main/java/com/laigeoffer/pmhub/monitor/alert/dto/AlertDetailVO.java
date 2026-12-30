package com.laigeoffer.pmhub.monitor.alert.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 告警详情 / 历史列表行响应。
 * <p>
 * 只暴露页面展示所需字段，不包含表内部去重键、登录用户 ID 或任何通道凭据；
 * 各通道最近通知记录放在 {@code notifications} 中。
 *
 * @author pmhub
 */
@Data
public class AlertDetailVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 当前级别：URGENT / ATTENTION */
    private String level;

    /** 首次触发级别 */
    private String triggerLevel;

    /** 来源类型：SERVICE / HEAP / THREAD_POOL */
    private String sourceType;

    /** 规则编码 */
    private String metricCode;

    /** 规则中文名 */
    private String metricName;

    private String serviceName;

    private String serviceLabel;

    /** 实例定位键，服务级告警可为空 */
    private String instanceKey;

    /** 线程池 Bean 名 */
    private String poolBeanName;

    /** 线程池业务名 */
    private String poolBusinessName;

    /** 告警对象展示名 */
    private String targetName;

    private String currentValue;

    private String thresholdValue;

    /** 告警说明 */
    private String message;

    /** 处理建议 */
    private String advice;

    /** 状态：ACTIVE / RECOVERED */
    private String status;

    /** 处理状态：UNACKNOWLEDGED / PROCESSING / RECOVERED */
    private String handleStatus;

    /** 处理人姓名 */
    private String handlerName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handledAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date triggeredAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date lastSeenAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date recoveredAt;

    /** 持续秒数；活动告警未恢复时可为空，前端按当前时间计算 */
    private Long durationSeconds;

    /** 各启用渠道最近一次通知记录 */
    private List<NotificationItem> notifications = new ArrayList<>();

    @Data
    public static class NotificationItem implements Serializable {
        private static final long serialVersionUID = 1L;
        private String channelCode;
        private String channelName;
        private String status;
        private String targetSummary;
        private String message;
        private Integer retryCount;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
        private Date lastAttemptAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
        private Date sentAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
        private Date nextRetryAt;
    }
}