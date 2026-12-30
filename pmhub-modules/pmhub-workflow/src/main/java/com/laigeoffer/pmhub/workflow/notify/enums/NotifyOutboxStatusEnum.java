package com.laigeoffer.pmhub.workflow.notify.enums;

/**
 * 发件箱记录状态。
 * <p>
 * 只有四个值，故意没有"发送中"：加了中间态就得处理"进程崩了卡在中间态"的回收，
 * 而这件事用 next_time 表达"暂时别碰"更简单——租约到期自然恢复。
 *
 * @author pmhub
 */
public enum NotifyOutboxStatusEnum {

    /** 待发送：还在自动重试，Job 会捞它 */
    PENDING(0, "待发送"),

    /** 已发送：终态 */
    SENT(1, "已发送"),

    /** 重试耗尽：自动重试不干了，等人工在管理端点重发 */
    FAILED(2, "发送失败待处理"),

    /**
     * 已跳过：接收人没有可用的收件地址（比如学生没填邮箱）。
     * <p>
     * 单独一个状态而不是直接不插记录，是因为"有多少条因为没地址被跳过"
     * 本身是需要被看见的事实——否则运维会以为"没有失败"，其实是"根本没发"。
     */
    SKIPPED(3, "已跳过");

    private final int code;
    private final String label;

    NotifyOutboxStatusEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static NotifyOutboxStatusEnum of(Integer code) {
        if (code == null) {
            return null;
        }
        for (NotifyOutboxStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
