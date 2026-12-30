package com.laigeoffer.pmhub.workflow.apply.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目申报单。
 * <p>
 * 为什么单独一张表，不直接往 pmhub_project 里塞 status：
 * 申报单会被驳回、要改完重交、要保留每一轮的意见，它有自己的生命周期；
 * 正式项目立项之后才进入"做任务"的生命周期。两者混在一张表里，status 字段会打架。
 * 所以这里只存"申报这件事"，通过后调 project 服务建正式项目，把 id 回填到 projectId。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_apply")
public class ProjectApply implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 申报编号，形如 SB202610210001 */
    private String applyNo;

    /** 审批类型编码，对应 pmhub_approval_flow.flow_key */
    private String typeCode;

    /** 列表统一标题 */
    private String title;

    /** 项目名称 */
    private String projectName;

    /** 项目简介 */
    private String description;

    /** 所属学院（sys_dept.dept_id），第一级审批人就在这个学院里选 */
    private Long collegeId;

    /** 学院名称快照。存快照是为了防止学院改名后历史单据跟着变 */
    private String collegeName;

    /** 项目负责人（学生）user_id */
    private Long leaderId;

    /** 负责人姓名快照 */
    private String leaderName;

    /** 成员列表 JSON，结构由前端定，后端不拆开存 */
    private String memberJson;

    /** 动态表单填写值 JSON 字符串 */
    private String formData;

    /** 保存或提交时的表单结构快照 JSON 字符串 */
    private String formSchemaSnapshot;

    /** 申请经费 */
    private BigDecimal budget;

    /** 计划开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date beginTime;

    /** 计划结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date endTime;

    /** 附件 id，逗号分隔 */
    private String attachmentIds;

    /**
     * 当前状态，存 {@link com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum} 的 code。
     * 存字符串不存数字：出了问题 select 一眼能看懂卡在哪一步。
     */
    private String status;

    /** 当前审批节点 code，为空表示不在审批中 */
    private String currentNode;

    /** 当前该谁审。「我的待办」就是按这个字段查的，不用关联 node 表 */
    private Long currentApproverId;

    /** 第几轮。被驳回后重新提交 +1，旧一轮的审批记录一条不删 */
    private Integer round;

    /** 乐观锁版本号，防止两个人同时审批把状态覆盖掉 */
    private Integer version;

    /** 立项通过后，project 服务建出来的正式项目 id */
    private String projectId;

    /** 关联业务项目 id（预算申报使用） */
    private String bizProjectId;

    /** 关联项目名称快照 */
    private String bizProjectName;

    /** 最近一条审批意见，列表页直接展示，不用再查 node 表 */
    private String lastComment;

    /** 首次提交时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date submittedTime;

    /** 终审完成时间（通过或最后一次驳回） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishedTime;

    private String createdBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    private String updatedBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;

    /** 逻辑删除，0 未删 1 已删 */
    @TableLogic
    private Integer deleted;
}
