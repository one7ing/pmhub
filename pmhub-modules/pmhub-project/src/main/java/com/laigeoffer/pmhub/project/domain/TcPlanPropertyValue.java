package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 测试计划自定义属性值。
 *
 * @author pmhub
 */
@TableName("tc_plan_property_value")
@Data
public class TcPlanPropertyValue implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String planId;

    private String propertyId;

    private String valueText;

    private Date createdTime;

    private Date updatedTime;
}