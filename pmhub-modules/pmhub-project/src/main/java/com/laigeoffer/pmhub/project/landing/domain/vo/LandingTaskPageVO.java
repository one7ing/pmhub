package com.laigeoffer.pmhub.project.landing.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 落地任务分页展示对象。
 *
 * @author pmhub
 */
@Data
public class LandingTaskPageVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String applyId;

    private String applyNo;

    private String typeCode;

    private String title;

    private String postAction;

    /** 终审动作中文名 */
    private String postActionName;

    private Integer status;

    /** 状态中文名 */
    private String statusName;

    private Integer retryCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date nextTime;

    private String lastError;

    private String projectId;

    /** 项目名称，从任务业务快照读取，列表直接展示名称不展示内部 id */
    private String projectName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishedTime;
}