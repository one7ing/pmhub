package com.laigeoffer.pmhub.workflow.notify.channel;

import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;

/**
 * 通知渠道抽象。
 * <p>
 * <b>加渠道只需要实现这个接口并标 @Component</b>，业务代码、Job、表结构都不用动。
 * Spring 会把所有实现收集成 List，Service 构造时转成 Map&lt;code, 实现&gt; 按渠道路由。
 * <p>
 * 这里要说清一件事：<b>渠道可扩展性来自这个接口，不来自 MQ。</b>
 * 就算上了 MQ，消费者里照样要按 channel 分支，依然要改代码。
 * MQ 解决的是解耦、削峰、重试；策略模式解决的是"加渠道不改调用方"。两件事。
 *
 * @author pmhub
 */
public interface NotifyChannel {

    /**
     * 渠道编码，和 pmhub_notify_outbox.channel 对应。
     * 约定用大写下划线：LOG / EMAIL / WECOM。
     */
    String code();

    /**
     * 这个渠道是否需要"收件地址"。
     * <p>
     * 邮件需要——得知道发给谁；
     * 群机器人不需要——消息固定发到一个群，和接收人是谁无关。
     * <p>
     * 默认 true，是为了让已有实现和调用方都不用改。
     * 但这个判断必须在发送前做，否则不需要地址的渠道会被"解析邮箱失败"这条链路误杀，
     * 明明能发出去的消息，卡死在"接收人未配置收件地址"上。
     */
    default boolean requiresAddress() {
        return true;
    }

    /**
     * 收件地址是否可用。
     * <p>
     * 返回 false 时这条通知会被标记为"已跳过"，而且<b>不计重试次数</b>——
     * 因为地址不对这件事，重试多少次都不会自己变好。
     * <p>
     * 目前实现里只有邮件需要判断格式；群机器人恒为可用，直接返回 true。
     * 不需要地址的渠道（见 {@link #requiresAddress()}）直接返回 true 即可。
     */
    boolean addressUsable(String addr);

    /**
     * 真正发送。
     * <p>
     * 抛异常 = 可重试的失败（超时、限流、对方 5xx）；
     * 正常返回 = 成功。没有第三种返回值，调用方靠这个写状态。
     * <p>
     * 永久失败（比如地址格式对但域名不存在）也抛异常，
     * 让它走完重试之后转人工——区分两种失败需要各渠道自己定义异常类型，
     * 现阶段不值得引入，先统一当可重试。
     */
    void send(NotifyOutbox msg) throws Exception;
}
