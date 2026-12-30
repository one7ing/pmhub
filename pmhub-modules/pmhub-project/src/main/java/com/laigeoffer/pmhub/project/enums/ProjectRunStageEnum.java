package com.laigeoffer.pmhub.project.enums;

/**
 * 项目执行阶段。
 * <p>
 * 中期检查/结项验收审批已下线，阶段改由项目设置手动维护，只写 1 进行中 / 3 已结项 / 9 已终止。
 * 历史数据里的 2（中期已通过）对外统一按「进行中」展示与统计。
 * <p>
 * stage_code 是原项目那套企业研发阶段（研发设计输入/研发实施/交付验收/新产品导出），
 * 大创项目套不上，也没人去推进它，所以一直停在 0。
 *
 * @author pmhub
 */
public enum ProjectRunStageEnum {

    DOING(1, "进行中", 20),
    MID_PASSED(2, "进行中", 65),
    FINISHED(3, "已结项", 100),
    TERMINATED(9, "已终止", 0);

    private final Integer code;
    private final String label;
    /**
     * 进入该阶段后项目的完成度（百分比）
     */
    private final Integer progress;

    ProjectRunStageEnum(Integer code, String label, Integer progress) {
        this.code = code;
        this.label = label;
        this.progress = progress;
    }

    public Integer getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public Integer getProgress() {
        return progress;
    }

    public static String getLabelByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ProjectRunStageEnum item : values()) {
            if (item.code.equals(code)) {
                return item.label;
            }
        }
        return null;
    }

    public static ProjectRunStageEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ProjectRunStageEnum item : values()) {
            if (item.code.equals(code)) {
                return item;
            }
        }
        return null;
    }
}
