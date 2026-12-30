package com.laigeoffer.pmhub.workflow.notify.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 站内通知。
 * <p>
 * 站内通知只做同步写库，不参与发送重试；外部通知统一走发件箱。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_notify_message")
public class NotifyMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 接收人 user_id */
    private Long userId;

    /** 通知标题 */
    private String title;

    /** 通知正文 */
    private String content;

    /** 业务类型，由调用方传入 */
    private String bizType;

    /** 业务 id */
    private String bizId;

    /** 0 未读 1 已读 */
    private Integer readFlag;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date readTime;
}