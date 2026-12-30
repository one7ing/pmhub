package com.laigeoffer.pmhub.base.core.annotation;

import java.lang.annotation.*;

/**
 * 限流注解容器（支持在同一个方法上重复标注 {@link RateLimiter}）
 *
 * @author canghe
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimiters {
    RateLimiter[] value();
}
