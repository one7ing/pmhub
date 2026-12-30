package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 审批节点整体状态（由同轮同 seq 的多行审批人状态推导，不落库）。
 *
 * @author pmhub
 */
public enum NodeStatusEnum {

    /** 任一行已驳回 */
    REJECTED("REJECTED", "已驳回"),

    /** 全部通过，或或签已有 1 人通过其余取消 */
    PASSED("PASSED", "已通过"),

    /** 存在待处理或等待中行 */
    PROCESSING("PROCESSING", "处理中"),

    /** 后续节点尚未激活，全部未开始 */
    NOT_STARTED("NOT_STARTED", "未开始"),

    /** 因撤回、整单驳回或其他审批人通过而全部取消 */
    CANCELED("CANCELED", "已取消");

    private final String code;

    private final String label;

    NodeStatusEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}