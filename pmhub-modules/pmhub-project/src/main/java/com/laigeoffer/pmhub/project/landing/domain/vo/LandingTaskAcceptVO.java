package com.laigeoffer.pmhub.project.landing.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 落地任务接收结果。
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

    /** 当前任务状态 */
    private Integer status;

    /** 是否为重复投递 */
    private Boolean duplicate;
}