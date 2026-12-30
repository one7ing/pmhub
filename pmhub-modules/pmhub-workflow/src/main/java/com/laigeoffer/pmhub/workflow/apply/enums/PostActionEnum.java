package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 审批终审通过后的业务动作。
 *
 * @author pmhub
 */
public enum PostActionEnum {

    /** 仅留档，不触发业务动作 */
    NONE("NONE", "仅留档"),

    /** 项目申报通过后立项 */
    CREATE_PROJECT("CREATE_PROJECT", "立项"),

    /** 预算申报通过后累加项目预算 */
    UPDATE_PROJECT_BUDGET("UPDATE_PROJECT_BUDGET", "累加项目预算");

    private final String code;

    private final String label;

    PostActionEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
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
    public static PostActionEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (PostActionEnum item : values()) {
            if (item.code.equals(code)) {
                return item;
            }
        }
        return null;
    }
}