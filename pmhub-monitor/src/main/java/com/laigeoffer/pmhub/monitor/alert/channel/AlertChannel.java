package com.laigeoffer.pmhub.monitor.alert.channel;

/**
 * 告警通知通道策略接口。
 * <p>
 * 新增渠道只需要实现本接口并注册为 Spring Bean，再在
 * {@code pmhub.monitor.alert.channels} 中加入渠道编码即可，
 * 不需要修改告警评估、分发器和看板接口。
 *
 * @author pmhub
 */
public interface AlertChannel {

    /**
     * 渠道编码，如 EMAIL / WECOM，后续新增渠道按大写下划线命名。
     *
     * @return 渠道编码
     */
    String code();

    /**
     * 渠道中文名，用于看板状态展示和通知记录。
     *
     * @return 渠道中文名
     */
    String displayName();

    /**
     * 当前配置是否完整可用（有收件人 / 有 Webhook 等）。
     *
     * @return true 表示可直接发送
     */
    boolean isConfigured();

    /**
     * 发送一条告警。
     * <p>
     * 配置缺失返回 {@code SKIPPED}，发送失败返回 {@code FAILED}，
     * 不向调度线程抛出异常。
     *
     * @param message 告警消息
     * @return 发送结果
     */
    AlertSendResult send(AlertMessage message);
}