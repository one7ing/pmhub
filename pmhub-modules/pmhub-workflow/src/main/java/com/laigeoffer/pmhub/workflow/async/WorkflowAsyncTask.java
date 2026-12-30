package com.laigeoffer.pmhub.workflow.async;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * workflow 服务异步导入导出任务（独立任务表，不与 project 跨库耦合）。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_workflow_async_task")
public class WorkflowAsyncTask implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private Long userId;
    private String userName;
    private String projectId;
    private String bizType;
    private String taskName;
    private String status;
    private Integer totalCount;
    private Integer successCount;
    private Integer failCount;
    private String queryParams;
    /** 运行中去重键，终态置 NULL */
    private String dedupKey;
    private String resultFileId;
    private String errorFileId;
    private String errorMessage;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date resultExpireTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date downloadTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date destroyTime;

    private Integer destroyed;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date startTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishTime;

    private Integer deleted;
    private String createBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    private String updateBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

    /** 是否复用已有运行中任务（不落库） */
    @TableField(exist = false)
    private Boolean reused;

    /** 任务进度快照（不落库） */
    @TableField(exist = false)
    private ProgressSnapshot progress;
}