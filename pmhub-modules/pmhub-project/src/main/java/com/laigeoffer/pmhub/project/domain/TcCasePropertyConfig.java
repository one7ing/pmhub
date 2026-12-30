package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 用例属性配置（可复用的属性集合模板）。
 *
 * @author pmhub
 */
@TableName("tc_case_property_config")
@Data
public class TcCasePropertyConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String name;

    private String propertyIdsJson;

    private Integer systemFlag;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;
}