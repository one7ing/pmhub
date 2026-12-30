package com.laigeoffer.pmhub.workflow.apply.landing.enums;

/**
 * 落地任务投递状态。
 *
 * @author pmhub
 */
public enum LandingDispatchStatusEnum {

    /** 待投递，等待异步或定时投递 */
    PENDING(0, "待投递"),

    /** 项目服务已接收 */
    DELIVERED(1, "已接收"),

    /** 自动投递耗尽，等待人工重新投递 */
    MANUAL(2, "投递失败待人工");

    private final int code;
    private final String label;

    LandingDispatchStatusEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * 获取状态编码。
     *
     * @return 状态编码
     */
    public int getCode() {
        return code;
    }

    /**
     * 获取中文文案。
     *
     * @return 中文文案
     */
    public String getLabel() {
        return label;
    }
}