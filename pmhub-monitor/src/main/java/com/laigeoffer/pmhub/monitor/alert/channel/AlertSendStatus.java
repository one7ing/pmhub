package com.laigeoffer.pmhub.monitor.alert.channel;

/**
 * 告警渠道发送结果状态。
 *
 * @author pmhub
 */
public enum AlertSendStatus {

    /** 已发送成功 */
    SENT,

    /** 发送失败，可重试 */
    FAILED,

    /** 配置缺失，跳过发送，不计失败重试 */
    SKIPPED
}