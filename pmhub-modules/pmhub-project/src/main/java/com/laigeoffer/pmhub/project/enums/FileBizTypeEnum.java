package com.laigeoffer.pmhub.project.enums;

/**
 * 材料类型。
 * <p>
 * 版本号是按「项目 + 材料类型」这一维度自增的，不是按整个项目自增：
 * 申报书改第 3 版和中期报告改第 3 版是两件互不干扰的事，
 * 用一个计数器会把两类材料的版本搅在一起。
 *
 * @author pmhub
 */
public enum FileBizTypeEnum {

    /** 过程材料 */
    PROCESS("process", "过程材料"),

    /** 申报书 */
    APPLY_BOOK("apply_book", "申报书"),

    /** 中期报告 */
    MID_REPORT("mid_report", "中期报告"),

    /** 结题报告 */
    FINAL_REPORT("final_report", "结题报告"),

    /** 其他 */
    OTHER("other", "其他");

    private final String code;

    private final String label;

    FileBizTypeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static String labelOf(String code) {
        for (FileBizTypeEnum item : values()) {
            if (item.code.equals(code)) {
                return item.label;
            }
        }
        return OTHER.label;
    }

    /**
     * 兼容早期前端直接传中文分类的情况，统一转换为 code。
     */
    public static String normalize(String input) {
        if (input == null || input.trim().isEmpty()) {
            return OTHER.code;
        }
        String value = input.trim();
        for (FileBizTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(value) || item.label.equals(value)) {
                return item.code;
            }
        }
        return OTHER.code;
    }
}
