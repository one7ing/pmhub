package com.laigeoffer.pmhub.base.core.enums;

/**
 * 预警类型。
 * <p>
 * 类型同时决定了三件事：默认级别、业务归属（任务 / 材料）、页面上的标签颜色，
 * 所以放在枚举里一次定义，扫描任务和查询接口都从这儿取，避免两边各写一套 if。
 *
 * @author pmhub
 */
public enum NotifyTypeEnum {

    /** 任务即将到期，还没过截止日 */
    TASK_NEAR("TASK_NEAR", "任务待逾期", "TASK", 2),

    /** 任务已经过了截止日还没完成 */
    TASK_OVERDUE("TASK_OVERDUE", "任务已逾期", "TASK", 3),

    /** 中期检查材料临近截止 */
    MATERIAL_MID("MATERIAL_MID", "中期材料临期", "MATERIAL", 2),

    /** 结题验收材料临近截止 */
    MATERIAL_FINISH("MATERIAL_FINISH", "结题材料临期", "MATERIAL", 3);

    private final String code;
    private final String label;
    private final String bizType;
    private final Integer level;

    NotifyTypeEnum(String code, String label, String bizType, Integer level) {
        this.code = code;
        this.label = label;
        this.bizType = bizType;
        this.level = level;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getBizType() {
        return bizType;
    }

    public Integer getLevel() {
        return level;
    }

    public static NotifyTypeEnum of(String code) {
        for (NotifyTypeEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public static String labelOf(String code) {
        NotifyTypeEnum value = of(code);
        return value == null ? code : value.label;
    }
}
