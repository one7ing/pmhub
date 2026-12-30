package com.laigeoffer.pmhub.system.async;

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
 * system 服务异步任务（sys_async_task 表）。
 *
 * @author pmhub
 */
@Data
@TableName("sys_async_task")
public class SysAsyncTask implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private Long userId;
    private String projectId;
    private String bizType;
    private String taskName;
    private String status;
    private Integer totalCount;
    private Integer successCount;
    private Integer failCount;
    private String queryParams;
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

    @TableField(exist = false)
    private Boolean reused;

    /** 提交接口返回给前端的任务ID别名（与 id 相同） */
    @TableField(exist = false)
    private String taskId;

    @TableField(exist = false)
    private ProgressSnapshot progress;
}