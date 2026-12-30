package com.laigeoffer.pmhub.base.core.enums;

/**
 * 限流类型
 *
 * @author canghe
 */

public enum LimitType {
    /**
     * 默认策略全局限流
     */
    DEFAULT,

    /**
     * 根据请求者IP进行限流
     */
    IP,

    /**
     * 根据账号进行限流（key 需配置 SpEL 表达式从方法参数中解析账号标识，如 "#form.username"）
     */
    ACCOUNT
}
