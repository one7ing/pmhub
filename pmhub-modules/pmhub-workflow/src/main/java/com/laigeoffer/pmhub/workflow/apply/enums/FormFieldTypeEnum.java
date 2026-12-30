package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 动态表单字段类型。
 *
 * @author pmhub
 */
public enum FormFieldTypeEnum {

    INPUT("input", "单行文本"),
    TEXTAREA("textarea", "多行文本"),
    NUMBER("number", "数字"),
    DATE("date", "日期"),
    DATE_RANGE("dateRange", "日期范围"),
    SELECT("select", "单选"),
    MULTI_SELECT("multiSelect", "多选"),
    UPLOAD("upload", "附件"),
    USER("user", "人员");

    private final String code;

    private final String label;

    FormFieldTypeEnum(String code, String label) {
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
     * @param code 字段类型编码
     * @return 枚举或 null
     */
    public static FormFieldTypeEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (FormFieldTypeEnum item : values()) {
            if (item.code.equals(code)) {
                return item;
            }
        }
        return null;
    }
}