package com.laigeoffer.pmhub.base.core.annotation;


import com.laigeoffer.pmhub.base.core.constant.CacheConstants;
import com.laigeoffer.pmhub.base.core.enums.LimitType;

import java.lang.annotation.*;

/**
 * 限流注解
 *
 * <p>支持重复标注（如登录接口同时配置 IP 维度 + 账号维度限流），配合 {@link RateLimiters} 容器使用。
 * <ul>
 *     <li>limitType = DEFAULT/IP 时，key 为固定字符串，作为限流维度前缀（如 "rate_limit:login"）；</li>
 *     <li>limitType = ACCOUNT 时，key 为 SpEL 表达式，从方法参数解析账号标识（如 "#form.username"），
 *         解析结果作为账号维度；触发限流后账号将被封禁 lockTime 分钟。</li>
 * </ul>
 *
 * @author canghe
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Repeatable(RateLimiters.class)
public @interface RateLimiter {
    /**
     * 限流key
     */
    public String key() default CacheConstants.RATE_LIMIT_KEY;

    /**
     * 限流时间,单位秒
     */
    public int time() default 60;

    /**
     * 限流次数
     */
    public int count() default 100;

    /**
     * 限流类型
     */
    public LimitType limitType() default LimitType.DEFAULT;

    /**
     * 账号封禁时长,单位分钟,默认10分钟（仅 limitType = ACCOUNT 时生效；
     * 账号维度限流触发后写入封禁 key，封禁期间直接拒绝，不再进入限流逻辑）
     */
    public long lockTime() default 10;
}
