package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 审批服务立项时传过来的参数。
 * <p>
 * 这个类必须和 workflow 侧的
 * {@code com.laigeoffer.pmhub.workflow.apply.remote.dto.ApplyToProjectDTO} 字段保持一致，
 * 两边通过 JSON 对接。改字段要两边一起改。
 * <p>
 * 为什么不用 project 自己的 Project 实体接参数：
 * 申报单里的 collegeName / leaderName 是审批侧的字段，
 * project 表里根本没有这些列，塞进 Project 会多出一堆 @TableField(exist = false)，
 * 不如单独一个干净的入参对象。
 *
 * @author pmhub
 */
@Data
public class ApplyToProjectDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申报单 id */
    private String applyId;

    /** 申报编号，project 侧用它做幂等键 */
    private String applyNo;

    private String projectName;

    private String description;

    /** 项目负责人（学生）user_id */
    private Long leaderId;

    private String leaderName;

    /** 所属学院 dept_id */
    private Long collegeId;

    private String collegeName;

    private BigDecimal budget;

    private Date beginTime;

    private Date endTime;
}
