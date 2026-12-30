package com.laigeoffer.pmhub.workflow.notify.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 外部通知发件箱。
 * <p>
 * 业务调用通知服务后写入发件箱，由定时任务异步发送、退避重试。
 * 不设置业务幂等键，同一业务事件只由业务侧保证成功提交一次。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_notify_outbox")
public class NotifyOutbox implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 业务类型，如 APPLY_TODO、APPLY_REJECT、APPLY_PASS */
    private String bizType;

    /** 业务 id */
    private String bizId;

    /** 业务轮次，驳回重提后递增 */
    private Integer round;

    /** 渠道编码，对应 NotifyChannel#code() */
    private String channel;

    /** 接收人 user_id */
    private Long receiverId;

    /** 接收人姓名快照 */
    private String receiverName;

    /**
     * 收件地址快照。
     * <p>
     * 入队时不解析，发送前按 receiver_id 查询并回填。
     */
    private String receiverAddr;

    private String title;

    private String content;

    /**
     * 0 待发送 / 1 已发送 / 2 失败待处理 / 3 已跳过。
     * 见 {@link com.laigeoffer.pmhub.workflow.notify.enums.NotifyOutboxStatusEnum}
     */
    private Integer status;

    /** 已重试次数 */
    private Integer retryCount;

    /**
     * 下次可发送时间，空表示立即可发。
     * <p>
     * 发送前临时后推 5 分钟用于防止重复发送，失败时写入退避时间。
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date nextTime;

    /** 最后一次失败或跳过原因 */
    private String errorMsg;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date sentTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;
}