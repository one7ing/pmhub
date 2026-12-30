package com.laigeoffer.pmhub.workflow.apply.remote.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 传给 project 服务的立项参数。
 * <p>
 * 单独建一个 DTO，不复用 ProjectApply：
 * 审批单里有 status / currentApproverId / version 这些审批概念，project 不该看到；
 * project 有了新字段也不该倒逼审批模块改实体。两边各自演进，用这个 DTO 做契约。
 *
 * @author pmhub
 */
@Data
public class ApplyToProjectDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申报单 id */
    private String applyId;

    /** 申报编号，project 侧用它做幂等键（唯一索引） */
    private String applyNo;

    private String projectName;

    private String description;

    /** 项目负责人（学生） */
    private Long leaderId;

    private String leaderName;

    private Long collegeId;

    private String collegeName;

    private BigDecimal budget;

    private Date beginTime;

    private Date endTime;
}
