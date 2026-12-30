package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 预警记录。
 * <p>
 * 这张表最初只是"发企微前的去重台账"：只有 task_id / user_id / overdue，
 * 写完就没人读，因为消息走的是企业微信。学校场景没有企微，于是它被改成站内预警的数据源，
 * 定时任务负责写，预警提醒页面负责读。
 * <p>
 * 任务预警和材料预警共用这一张表，靠 {@code bizType} 区分：
 * 任务是 TASK（bizId = task_id），材料是 MATERIAL（bizId = project_id）。
 * 再建一张结构几乎一样的表没有意义，筛选和统计也要多写一遍。
 *
 * @author canghe
 * @date 2023-03-16 09:13
 */
@Data
@TableName("pmhub_project_task_notify")
public class ProjectTaskNotify {

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    /**
     * 项目id
     */
    private String projectId;
    /**
     * 任务id。材料预警时为空
     */
    private String taskId;
    /**
     * 任务名称。材料预警时放节点名
     */
    private String taskName;
    /**
     * 业务类型：TASK 任务 / MATERIAL 材料节点
     */
    private String bizType;
    /**
     * 业务对象 id：任务为 task_id，材料为 project_id
     */
    private String bizId;
    /**
     * 预警类型：TASK_NEAR / TASK_OVERDUE / MATERIAL_MID / MATERIAL_FINISH
     */
    private String notifyType;
    /**
     * 级别：1 提示 2 警告 3 严重
     */
    private Integer notifyLevel;
    /**
     * 标题，列表直接展示
     */
    private String title;
    /**
     * 正文
     */
    private String content;
    /**
     * 用户id
     */
    private Integer userId;
    /**
     * 企业微信id。学校场景全空，保留是为了不改动存量数据
     */
    private String userWxName;
    /**
     * 是否逾期：0 待逾期 1 已逾期
     */
    private Integer overdue;
    /**
     * 截止时间
     */
    private Date closeTime;
    /**
     * 0 未读 1 已读
     */
    private Integer readStatus;
    /**
     * 0 未处理 1 已处理
     */
    private Integer handleStatus;
    /**
     * 处理时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handleTime;
    /**
     * 处理人
     */
    private Long handleBy;
    /**
     * 生成日期，与 bizType/bizId/notifyType 一起做同日去重
     */
    private Date notifyDate;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;
}
