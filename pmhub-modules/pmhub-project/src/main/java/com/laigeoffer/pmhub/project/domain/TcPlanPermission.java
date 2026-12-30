package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 测试计划查看和编辑的追加授权。
 *
 * @author pmhub
 */
@TableName("tc_plan_permission")
@Data
public class TcPlanPermission implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String planId;

    /** ROLE / USER */
    private String subjectType;

    private String subjectId;

    private String subjectName;

    private String createdBy;

    private Date createdTime;
}