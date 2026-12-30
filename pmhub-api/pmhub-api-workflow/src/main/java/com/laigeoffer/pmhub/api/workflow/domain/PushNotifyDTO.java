package com.laigeoffer.pmhub.api.workflow.domain;

import java.io.Serializable;

/**
 * 通用通知入队请求。
 * <p>
 * 和审批通知不同，这里不传模板变量，标题正文由调用方给成品文案：
 * 任务预警要带项目名、截止日期、剩余天数，凑不成一套通用模板，
 * 硬塞进模板引擎只会在模板里堆一堆 if。
 * <p>
 * 这个模块没有引入 lombok（和 pmhub-api 下其他 DTO 保持一致），访问器手写。
 *
 * @author pmhub
 */
public class PushNotifyDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 业务类型，如 MATERIAL_FINISH / TASK_NEAR，落进 outbox.biz_type 方便按类型排查 */
    private String bizType;

    /** 业务对象 id */
    private String bizId;

    /** 轮次，没有就传 1。和 bizId 一起构成幂等键的一部分 */
    private Integer round;

    /** 接收人 user_id */
    private Long receiverId;

    /** 接收人姓名，可为空，发送前解析地址时会补齐 */
    private String receiverName;

    private String title;

    private String content;

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public String getBizId() {
        return bizId;
    }

    public void setBizId(String bizId) {
        this.bizId = bizId;
    }

    public Integer getRound() {
        return round;
    }

    public void setRound(Integer round) {
        this.round = round;
    }

    public Long getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(Long receiverId) {
        this.receiverId = receiverId;
    }

    public String getReceiverName() {
        return receiverName;
    }

    public void setReceiverName(String receiverName) {
        this.receiverName = receiverName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
