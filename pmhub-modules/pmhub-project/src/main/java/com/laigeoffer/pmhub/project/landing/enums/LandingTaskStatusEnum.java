package com.laigeoffer.pmhub.project.landing.enums;

/**
 * 项目服务落地任务状态。
 *
 * @author pmhub
 */
public enum LandingTaskStatusEnum {

    /** 待处理：包含自动重试中 */
    PENDING(0, "待处理"),

    /** 成功：业务已经落地 */
    SUCCESS(1, "成功"),

    /** 失败转人工：自动重试耗尽或不可重试错误 */
    FAILED(2, "失败转人工");

    private final int code;

    private final String label;

    LandingTaskStatusEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 按状态码获取枚举，找不到返回 null。
     *
     * @param code 状态码
     * @return 枚举
     */
    public static LandingTaskStatusEnum of(Integer code) {
        if (code == null) {
            return null;
        }
        for (LandingTaskStatusEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }
}