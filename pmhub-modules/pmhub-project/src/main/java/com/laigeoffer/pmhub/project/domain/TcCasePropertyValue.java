package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 用例自定义属性值。
 *
 * @author pmhub
 */
@TableName("tc_case_property_value")
@Data
public class TcCasePropertyValue implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String caseId;

    private String propertyId;

    private String valueText;
}