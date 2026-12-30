package com.laigeoffer.pmhub.workflow.apply.enums;

/**
 * 审批事件，也就是"用户点了什么按钮"。
 * <p>
 * 状态机只认 (当前状态, 事件) 这一对，不认"哪个接口调的"。
 * 所以"通过"和"驳回"是两个事件，不能用一个 boolean 表达。
 *
 * @author pmhub
 */
public enum ApplyEventEnum {

    /** 学生提交（草稿 -> 第一级待审） */
    SUBMIT("SUBMIT", "提交"),

    /** 审批人点通过 */
    APPROVE("APPROVE", "通过"),

    /** 审批人点驳回 */
    REJECT("REJECT", "驳回"),

    /** 申请人主动撤回，退回草稿 */
    WITHDRAW("WITHDRAW", "撤回"),

    /** 被驳回后改完重新提交 */
    RESUBMIT("RESUBMIT", "重新提交");

    private final String code;

    private final String label;

    ApplyEventEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}
