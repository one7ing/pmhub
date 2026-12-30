package com.laigeoffer.pmhub.monitor.instance;

/**
 * 实例可达状态。
 *
 * @author pmhub
 */
public enum InstanceStatus {

    /** 健康：Actuator health 返回 UP */
    UP("up"),
    /** 不健康：health 返回 DOWN 或组件失败 */
    DOWN("down"),
    /** 调用失败：连接拒绝 / 超时 / 5xx，状态未知 */
    UNKNOWN("unknown"),
    /** 注册中心无实例 */
    OFFLINE("offline");

    private final String code;

    InstanceStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
