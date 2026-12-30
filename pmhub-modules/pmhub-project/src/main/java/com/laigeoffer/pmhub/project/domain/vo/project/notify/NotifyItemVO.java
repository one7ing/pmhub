package com.laigeoffer.pmhub.project.domain.vo.project.notify;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 预警台账行。
 * <p>
 * 联表带出项目名和学院名：列表要按项目筛选、按学院看，前端只有 id 没法展示，
 * 一张表一行一次查询比前端逐行回查省得多。
 *
 * @author pmhub
 */
@Data
public class NotifyItemVO {

    private String id;

    /** TASK / MATERIAL */
    private String bizType;

    private String notifyType;

    /** 类型中文名，后端算好，前端不用维护一份映射 */
    private String notifyTypeName;

    /** 1 提示 2 警告 3 严重 */
    private Integer notifyLevel;

    private String title;

    private String content;

    private String projectId;

    private String projectName;

    private Long collegeId;

    private String collegeName;

    private String taskId;

    private String taskName;

    /** 接收人 */
    private Long userId;

    private String userName;

    /** 0 待逾期 1 已逾期 */
    private Integer overdue;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date closeTime;

    /** 剩余天数，负数表示已逾期。列表上直接显示"还剩 3 天" */
    private Long remainDays;

    private Integer readStatus;

    private Integer handleStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handleTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
}
