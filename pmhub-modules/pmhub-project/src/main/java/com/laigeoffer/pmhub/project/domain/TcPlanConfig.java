package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 执行配置（项目默认 / 计划级必填矩阵）。
 *
 * @author pmhub
 */
@TableName("tc_plan_config")
@Data
public class TcPlanConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** PROJECT / PLAN */
    private String scope;

    private String projectId;

    private String planId;

    private String requireJson;

    private String updatedBy;

    private Date updatedTime;
}