package com.laigeoffer.pmhub.monitor.alert.channel;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 告警渠道发送结果。
 *
 * @author pmhub
 */
@Data
public class AlertSendResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 发送状态 */
    private AlertSendStatus status;

    /** 发送说明或失败原因 */
    private String message;

    /** 目标摘要（收件人数或群机器人，不存密钥） */
    private String targetSummary;

    /** 本次尝试时间 */
    private Date attemptedAt;

    public static AlertSendResult sent(String message, String targetSummary, Date attemptedAt) {
        return of(AlertSendStatus.SENT, message, targetSummary, attemptedAt);
    }

    public static AlertSendResult failed(String message, String targetSummary, Date attemptedAt) {
        return of(AlertSendStatus.FAILED, message, targetSummary, attemptedAt);
    }

    public static AlertSendResult skipped(String message, String targetSummary, Date attemptedAt) {
        return of(AlertSendStatus.SKIPPED, message, targetSummary, attemptedAt);
    }

    private static AlertSendResult of(AlertSendStatus status, String message,
                                      String targetSummary, Date attemptedAt) {
        AlertSendResult result = new AlertSendResult();
        result.setStatus(status);
        result.setMessage(message);
        result.setTargetSummary(targetSummary);
        result.setAttemptedAt(attemptedAt == null ? new Date() : attemptedAt);
        return result;
    }
}