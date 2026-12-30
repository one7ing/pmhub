package com.laigeoffer.pmhub.workflow.apply.landing.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 申报审批通过后的落地任务投递记录。
 * <p>
 * 本表只负责把任务可靠送到项目服务，不记录项目立项和预算累加的执行结果。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_apply_landing_dispatch")
public class ApplyLandingDispatch implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 申报单 id，跨服务幂等键 */
    private String applyId;

    /** 申报单号快照 */
    private String applyNo;

    /** 审批类型编码快照 */
    private String typeCode;

    /** 申报标题快照 */
    private String title;

    /** 终审动作：CREATE_PROJECT / UPDATE_PROJECT_BUDGET */
    private String postAction;

    /** 落地业务数据快照 JSON */
    private String payloadJson;

    /** 状态：0 待投递，1 已接收，2 投递失败待人工 */
    private Integer status;

    /** 投递重试次数 */
    private Integer retryCount;

    /** 下次投递时间，同时作为抢占时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date nextTime;

    /** 最后一次投递失败原因 */
    private String lastError;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    /** 更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;

    /** 项目服务确认接收时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date deliveredTime;
}