package com.laigeoffer.pmhub.project.domain;

/**
 * @author canghe
 * @date 2022-12-12 14:06
 */

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.laigeoffer.pmhub.project.domain.vo.project.log.ForUpdate;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目-任务表
 * @author canghe
 * @date 2022-12-12 13:57
 */
@Data
@TableName("pmhub_project_task")
public class ProjectTask implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键id
     */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /**
     * 创建人
     */
    private String createdBy;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
    @TableField(exist = false)
    private String createdDate;

    /**
     * 更新人
     */
    private String updatedBy;

    /**
     * 更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;

    /**
     * 任务名称
     */
    @ForUpdate(fieldName = "任务名称")
    private String taskName;

    /**
     * 项目id
     */
    private String projectId;

    /**
     * 任务优先级
     */
    @ForUpdate(fieldName = "任务优先级")
    private Integer taskPriority;

    /**
     * 工期（天）。
     * <p>
     * 排期引擎的输入，0 表示关键节点（只标时点、不占工期）。
     * 为空时由 begin_time / end_time 推导，推导结果会在首次重算时落库，
     * 避免每次重算都因为日期被人改过而算出不同工期。
     */
    @ForUpdate(fieldName = "工期")
    private Integer duration;

    /**
     * 是否关键节点任务。
     * <p>
     * 注意和台账的「里程碑」不是一回事：那边是中期检查/结题验收的审核节点，
     * 这边是计划里一个零工期的标记点，所以单独用一个字段而不是复用类型表。
     */
    private Integer isMilestone;

    /**
     * 用户id
     */
    private Long userId;

    /**
     * 项目阶段id
     */
    private String projectStageId;

    /**
     * 任务描述
     */
    @ForUpdate(fieldName = "描述")
    private String description;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @ForUpdate(fieldName = "开始时间")
    private Date beginTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @ForUpdate(fieldName = "结束时间")
    private Date endTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @ForUpdate(fieldName = "截止时间")
    private Date closeTime;
    private String taskPid;
    private String assignTo;
    @ForUpdate(fieldName = "任务状态")
    private Integer status;
    @ForUpdate(fieldName = "执行状态")
    private Integer executeStatus;
    @ForUpdate(fieldName = "任务进度")
    private BigDecimal taskProcess;
    private Integer deleted;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date deletedTime;
    private String taskFlow;

    /**
     * 工作项类型：REQUIREMENT 需求 / TASK 任务 / BUG 缺陷
     */
    private String workItemType;

    /**
     * 工作项编号，如 PM-1
     */
    private String identifier;

    /**
     * 项目内序号
     */
    private Integer seqNo;

}

