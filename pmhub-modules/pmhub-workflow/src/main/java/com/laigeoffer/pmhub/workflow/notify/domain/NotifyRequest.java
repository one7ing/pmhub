package com.laigeoffer.pmhub.workflow.notify.domain;

import lombok.Data;

import java.io.Serializable;

/**
 * 通用通知请求。
 * <p>
 * 通知层不感知审批、申报等具体业务，只接收调用方组装好的业务类型、接收人和文案。
 *
 * @author pmhub
 */
@Data
public class NotifyRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 业务类型，如 APPLY_TODO、APPLY_REJECT、APPLY_PASS */
    private String bizType;

    /** 业务对象 id */
    private String bizId;

    /** 业务轮次，空值按第 1 轮处理 */
    private Integer round;

    /** 接收人用户 id */
    private Long receiverId;

    /** 接收人姓名快照，可为空 */
    private String receiverName;

    /** 通知标题 */
    private String title;

    /** 通知正文 */
    private String content;
}