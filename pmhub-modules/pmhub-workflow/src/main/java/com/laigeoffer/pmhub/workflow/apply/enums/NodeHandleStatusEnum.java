package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 单个审批节点（一行 pmhub_approval_node）的处理状态。
 * <p>
 * 注意和 {@link ApplyStatusEnum} 的区别：
 * ApplyStatus 描述整张单子走到哪一步，这个描述某一级上那一个人处理没处理。
 *
 * @author pmhub
 */
public enum NodeHandleStatusEnum {

    /** 等到当前审批人处理 */
    PENDING(0, "待处理"),

    /** 已通过 */
    PASS(1, "已通过"),

    /** 已驳回 */
    REJECT(2, "已驳回"),

    /** 已取消：或签他人通过、整单驳回或撤回后取消 */
    CANCELED(3, "已取消"),

    /** 已跳过：仅历史数据兼容 */
    SKIP(4, "已跳过"),

    /** 等待中：依次审批同节点排在后面、还没轮到 */
    WAITING(5, "等待中"),

    /** 未开始：后续节点还没轮到 */
    NOT_STARTED(6, "未开始");

    private final int code;

    private final String label;

    NodeHandleStatusEnum(int code, String label) {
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
     * 按编码取枚举，非法编码返回 null。
     *
     * @param code 编码
     * @return 枚举或 null
     */
    public static NodeHandleStatusEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (NodeHandleStatusEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }
}