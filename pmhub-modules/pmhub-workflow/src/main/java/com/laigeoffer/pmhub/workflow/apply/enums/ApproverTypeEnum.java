package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 节点审批来源。
 *
 * @author pmhub
 */
public enum ApproverTypeEnum {

    /** 配置时直接指定人员 */
    SPECIFIED(1, "指定人员"),

    /** 按角色在提交时解析人员 */
    ROLE(2, "按角色");

    private final int code;

    private final String label;

    ApproverTypeEnum(int code, String label) {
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
    public static ApproverTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ApproverTypeEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }
}