package com.laigeoffer.pmhub.project.landing.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 项目服务落地任务。
 * <p>
 * 申报服务负责把审批通过后的落地任务送过来，本表负责项目服务自己的执行、重试和人工兜底。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_project_landing_task")
public class ProjectLandingTask implements Serializable {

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

    /** 状态：0 待处理，1 成功，2 失败转人工 */
    private Integer status;

    /** 已失败次数 */
    private Integer retryCount;

    /** 下次可执行时间，同时作为抢占时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date nextTime;

    /** 最后失败原因 */
    private String lastError;

    /** 立项结果项目 id 或预算目标项目 id */
    private String projectId;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    /** 更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;

    /** 进入终态时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishedTime;
}