package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 申报单状态。
 * <p>
 * 只有五个值，而且<b>不包含级别</b>。
 * <p>
 * 原来有三个 PENDING_COUNSELOR / PENDING_COLLEGE / PENDING_SCHOOL，
 * 等于把"第几级"编进了状态名。那是写死三级时才成立的做法：
 * 审批级数一变成可配置的，状态枚举就跟不上了——配到第四级就得改枚举、
 * 加状态、补三条迁移，配置功能就白做了。
 * <p>
 * 现在停在哪一级由 apply.current_node 表示，状态只说"是不是在审批中"。
 * 界面上要显示"待学院审核"，用 current_node 去节点配置里取名称拼出来。
 *
 * @author pmhub
 */
public enum ApplyStatusEnum {

    /** 草稿：申请人还在改，没提交 */
    DRAFT("DRAFT", "草稿"),

    /** 审批中：具体停在哪一级看 current_node */
    PENDING("PENDING", "审批中"),

    /** 走完最后一级，已通过 */
    APPROVED("APPROVED", "已通过"),

    /** 任意一级驳回，等申请人改完重交 */
    REJECTED("REJECTED", "已驳回");

    private final String code;

    private final String label;

    ApplyStatusEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 是否处在审批过程中。撤回、驳回、通过都只允许发生在待审状态 */
    public boolean isPending() {
        return this == PENDING;
    }

    /**
     * 按 code 反查。
     * <p>
     * 兼容老值：PENDING_COUNSELOR / PENDING_COLLEGE / PENDING_SCHOOL 一律当 PENDING 处理。
     * 迁移脚本跑过之后库里不会有这些值了，但留着这段兜底，
     * 万一以后有人拿旧备份恢复数据，页面不会因为状态认不出来而报"状态异常"。
     */
    public static ApplyStatusEnum of(String code) {
        if (code == null) {
            return null;
        }
        if (code.startsWith("PENDING")) {
            return PENDING;
        }
        for (ApplyStatusEnum status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
