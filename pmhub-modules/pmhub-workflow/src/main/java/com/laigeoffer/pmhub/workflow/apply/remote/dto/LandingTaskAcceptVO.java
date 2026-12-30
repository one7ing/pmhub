package com.laigeoffer.pmhub.workflow.apply.remote.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 项目服务接收落地任务后的返回结果。
 *
 * @author pmhub
 */
@Data
public class LandingTaskAcceptVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申报单 id */
    private String applyId;

    /** 项目服务任务 id */
    private String taskId;

    /** 任务状态 */
    private Integer status;

    /** 是否重复投递命中已有任务 */
    private Boolean duplicate;
}