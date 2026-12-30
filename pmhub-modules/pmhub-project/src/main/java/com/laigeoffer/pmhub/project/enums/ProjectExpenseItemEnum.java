package com.laigeoffer.pmhub.project.enums;

/**
 * 项目支出科目。
 * <p>
 * 固定五类，不建配置表。要加第六类时改这里 + 前端下拉，
 * 存量数据按 item_code 汇总，不受影响。
 *
 * @author pmhub
 */
public enum ProjectExpenseItemEnum {

    EQUIPMENT("EQUIPMENT", "设备费"),

    MATERIAL("MATERIAL", "材料费"),

    TEST("TEST", "测试化验加工费"),

    TRAVEL("TRAVEL", "差旅费"),

    OTHER("OTHER", "其他支出");

    private final String code;
    private final String label;

    ProjectExpenseItemEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static ProjectExpenseItemEnum of(String code) {
        for (ProjectExpenseItemEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public static String labelOf(String code) {
        ProjectExpenseItemEnum value = of(code);
        return value == null ? code : value.label;
    }
}
