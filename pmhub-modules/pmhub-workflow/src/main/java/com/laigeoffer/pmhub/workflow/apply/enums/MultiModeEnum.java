package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 节点多人审批模式。
 *
 * @author pmhub
 */
public enum MultiModeEnum {

    /** 全部审批人都通过才通过 */
    COUNTERSIGN(1, "会签"),

    /** 任意一人通过即通过，其余取消 */
    ANY(2, "或签"),

    /** 按 user_id 升序依次审批 */
    SEQUENTIAL(3, "依次审批");

    private final int code;

    private final String label;

    MultiModeEnum(int code, String label) {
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
    public static MultiModeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (MultiModeEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }
}