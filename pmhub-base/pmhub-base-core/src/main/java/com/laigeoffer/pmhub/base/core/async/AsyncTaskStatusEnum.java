package com.laigeoffer.pmhub.base.core.async;

/**
 * 异步任务状态枚举。
 *
 * @author pmhub
 */
public enum AsyncTaskStatusEnum {

    /** 排队中 */
    PENDING("排队中"),
    /** 执行中 */
    RUNNING("执行中"),
    /** 成功 */
    SUCCESS("已完成"),
    /** 部分成功 */
    PARTIAL("部分完成"),
    /** 失败 */
    FAILED("失败");

    private final String statusName;

    AsyncTaskStatusEnum(String statusName) {
        this.statusName = statusName;
    }

    public String getStatusName() {
        return statusName;
    }

    /**
     * 判断是否为终态。
     */
    public boolean isTerminal() {
        return this == SUCCESS || this == PARTIAL || this == FAILED;
    }

    /**
     * 按名称解析，非法或空返回 null。
     */
    public static AsyncTaskStatusEnum fromName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String normalized = name.trim().toUpperCase();
        for (AsyncTaskStatusEnum value : values()) {
            if (value.name().equals(normalized)) {
                return value;
            }
        }
        return null;
    }

    /**
     * 获取状态中文名，未知状态原样返回。
     */
    public static String statusNameOf(String name) {
        AsyncTaskStatusEnum status = fromName(name);
        return status == null ? name : status.getStatusName();
    }
}