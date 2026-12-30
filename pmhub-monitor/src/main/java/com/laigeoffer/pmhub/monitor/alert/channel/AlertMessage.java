package com.laigeoffer.pmhub.monitor.alert.channel;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 告警通知通道无关的消息模型。
 * <p>
 * 各渠道按自己的呈现方式排版，不再把统一纯文本正文硬塞给所有渠道。
 *
 * @author pmhub
 */
@Data
public class AlertMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 告警记录 ID */
    private Long alertId;

    /** 告警唯一键 */
    private String alertKey;

    /** 当前级别：URGENT / ATTENTION */
    private String level;

    /** 级别中文名：紧急 / 关注 */
    private String levelLabel;

    /** 服务名 */
    private String serviceName;

    /** 服务中文名 */
    private String serviceLabel;

    /** 告警对象名称 */
    private String targetName;

    /** 告警指标中文名 */
    private String metricName;

    /** 当前值文案 */
    private String currentValue;

    /** 阈值文案 */
    private String thresholdValue;

    /** 告警说明 */
    private String message;

    /** 处理建议 */
    private String advice;

    /** 触发或刷新时间 */
    private Date occurredAt;

    /** 告警看板处理入口 */
    private String consoleUrl;
}