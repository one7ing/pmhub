package com.laigeoffer.pmhub.monitor.alert.channel;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertNotifyRecord;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 监控告警通知分发器。
 * <p>
 * 负责按配置顺序遍历启用的渠道、判断新告警/持续提醒/失败重试，并把每个渠道的
 * 最新发送结果写入通知记录。每个渠道独立 try/catch，单个渠道失败不影响其他渠道，
 * 也不会把异常抛回评估调度线程。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertDispatcher {

    /** 渠道发送失败后的重试间隔（毫秒） */
    static final long RETRY_DELAY_MILLIS = 5 * 60 * 1000L;

    /** 通知说明最大长度，与表字段保持一致 */
    private static final int MESSAGE_MAX_LEN = 500;

    /** 目标摘要最大长度，与表字段保持一致 */
    private static final int TARGET_MAX_LEN = 255;

    private final AlertChannelRegistry channelRegistry;
    private final MonitorAlertNotifyRecordMapper notifyMapper;
    private final MonitorProperties properties;

    /**
     * 新告警立即向全部启用渠道发送。
     *
     * @param alert 告警记录
     */
    public void dispatchNew(MonitorAlertRecord alert) {
        dispatch(alert, true);
    }

    /**
     * 活动告警按静默期、失败重试、配置补齐规则发送提醒。
     *
     * @param alert 活动告警记录
     */
    public void dispatchOngoing(MonitorAlertRecord alert) {
        dispatch(alert, false);
    }

    /**
     * 发送主流程。
     *
     * @param alert   告警记录
     * @param initial true 表示新告警首次发送
     */
    private void dispatch(MonitorAlertRecord alert, boolean initial) {
        if (alert == null || alert.getId() == null || !"ACTIVE".equals(alert.getStatus())) {
            return;
        }
        List<String> channelCodes = resolveEnabledChannelCodes();
        if (channelCodes.isEmpty()) {
            return;
        }
        AlertMessage message = buildMessage(alert);
        Date now = new Date();
        for (String code : channelCodes) {
            AlertChannel channel = channelRegistry.get(code);
            if (channel == null) {
                // 配置了未实现的渠道编码，只记录调试日志，不阻断其他渠道
                log.debug("[monitor-alert] 未找到告警通道实现，channel={}", code);
                continue;
            }
            try {
                MonitorAlertNotifyRecord existing = notifyMapper.selectByAlertAndChannel(alert.getId(), code);
                if (!initial && !shouldSendOngoing(channel, existing, now)) {
                    continue;
                }
                AlertSendResult result = sendSafely(channel, message, now);
                upsertNotifyRecord(alert, channel, existing, result);
            } catch (Exception e) {
                // 单个渠道的记录读取或保存失败不能阻断其他渠道
                log.warn("[monitor-alert] 告警 {} 渠道 {} 分发异常: {}",
                        alert.getId(), code, e.getMessage());
            }
        }
    }

    /**
     * 判断活动告警本轮是否需要调用该渠道。
     *
     * @param channel  渠道实现
     * @param existing 当前通知记录，可为空
     * @param now      当前时间
     * @return true 表示需要发送
     */
    private boolean shouldSendOngoing(AlertChannel channel, MonitorAlertNotifyRecord existing, Date now) {
        if (existing == null) {
            // 活动告警期间新增渠道或补齐配置时，立即补发一次
            return true;
        }
        String status = existing.getStatus();
        if (AlertSendStatus.FAILED.name().equals(status)) {
            // 失败记录按 nextRetryAt 退避重试，为空时立即重试
            return existing.getNextRetryAt() == null || !now.before(existing.getNextRetryAt());
        }
        if (AlertSendStatus.SKIPPED.name().equals(status)) {
            // 之前因未配置跳过：配置仍不完整就不重复尝试，补齐后立即发送
            return channel.isConfigured();
        }
        if (AlertSendStatus.SENT.name().equals(status)) {
            // 成功记录按静默期判断是否到达下一次持续提醒时间
            Date lastSuccess = existing.getSentAt() != null ? existing.getSentAt() : existing.getLastAttemptAt();
            if (lastSuccess == null) {
                return true;
            }
            int silenceMinutes = properties.getAlert() == null ? 30 : properties.getAlert().getSilenceMinutes();
            long intervalMillis = Math.max(0, silenceMinutes) * 60_000L;
            return now.getTime() - lastSuccess.getTime() >= intervalMillis;
        }
        // 未知状态按需要发送处理，让通知记录尽快回到正常状态
        return true;
    }

    /** 调用渠道发送，捕获异常并归一化为失败结果。 */
    private AlertSendResult sendSafely(AlertChannel channel, AlertMessage message, Date now) {
        try {
            AlertSendResult result = channel.send(message);
            if (result == null || result.getStatus() == null) {
                return AlertSendResult.failed("通道未返回有效发送结果", null, now);
            }
            if (result.getAttemptedAt() == null) {
                result.setAttemptedAt(now);
            }
            return result;
        } catch (Exception e) {
            String reason = StringUtils.isBlank(e.getMessage())
                    ? e.getClass().getSimpleName() : e.getMessage();
            return AlertSendResult.failed("通道发送异常：" + reason, null, now);
        }
    }

    /**
     * 按告警 ID + 渠道编码写入或更新通知记录。
     */
    private void upsertNotifyRecord(MonitorAlertRecord alert, AlertChannel channel,
                                    MonitorAlertNotifyRecord existing, AlertSendResult result) {
        Date attemptAt = result.getAttemptedAt() == null ? new Date() : result.getAttemptedAt();
        MonitorAlertNotifyRecord record = existing == null ? new MonitorAlertNotifyRecord() : existing;
        if (existing == null) {
            record.setAlertId(alert.getId());
            record.setChannelCode(channel.code());
            record.setCreatedAt(attemptAt);
        }
        record.setChannelName(channel.displayName());
        record.setStatus(result.getStatus().name());
        record.setTargetSummary(truncate(result.getTargetSummary(), TARGET_MAX_LEN));
        record.setMessage(truncate(result.getMessage(), MESSAGE_MAX_LEN));
        record.setLastAttemptAt(attemptAt);
        record.setUpdatedAt(attemptAt);

        if (result.getStatus() == AlertSendStatus.SENT) {
            // 成功：清空失败重试状态，记录最近成功时间
            record.setRetryCount(0);
            record.setSentAt(attemptAt);
            record.setNextRetryAt(null);
        } else if (result.getStatus() == AlertSendStatus.FAILED) {
            // 失败：保留上次成功时间，累计连续失败次数并安排 5 分钟后重试
            int retryCount = existing == null || existing.getRetryCount() == null ? 0 : existing.getRetryCount();
            record.setRetryCount(retryCount + 1);
            record.setNextRetryAt(new Date(attemptAt.getTime() + RETRY_DELAY_MILLIS));
        } else {
            // 跳过：不计失败重试，等待配置补齐后由活动告警评估补发
            record.setRetryCount(0);
            record.setNextRetryAt(null);
        }

        if (existing == null) {
            notifyMapper.insert(record);
        } else {
            notifyMapper.updateById(record);
        }
    }

    /**
     * 读取启用的渠道编码，去空白、转大写、去重并保持配置顺序。
     */
    private List<String> resolveEnabledChannelCodes() {
        List<String> codes = new ArrayList<>();
        if (properties == null || properties.getAlert() == null || properties.getAlert().getChannels() == null) {
            return codes;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String item : properties.getAlert().getChannels()) {
            if (StringUtils.isBlank(item)) {
                continue;
            }
            String code = item.trim().toUpperCase(Locale.ROOT);
            if (seen.add(code)) {
                codes.add(code);
            }
        }
        return codes;
    }

    /** 把告警记录转成通道无关消息对象。 */
    private AlertMessage buildMessage(MonitorAlertRecord alert) {
        AlertMessage message = new AlertMessage();
        message.setAlertId(alert.getId());
        message.setAlertKey(alert.getAlertKey());
        message.setLevel(alert.getLevel());
        message.setLevelLabel("URGENT".equalsIgnoreCase(alert.getLevel()) ? "紧急" : "关注");
        message.setServiceName(alert.getServiceName());
        message.setServiceLabel(alert.getServiceLabel());
        message.setTargetName(alert.getTargetName());
        message.setMetricName(alert.getMetricName());
        message.setCurrentValue(alert.getCurrentValue());
        message.setThresholdValue(alert.getThresholdValue());
        message.setMessage(alert.getMessage());
        message.setAdvice(alert.getAdvice());
        message.setOccurredAt(alert.getTriggeredAt());
        message.setConsoleUrl(properties.getAlert() == null ? null : properties.getAlert().getConsoleBaseUrl());
        return message;
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}