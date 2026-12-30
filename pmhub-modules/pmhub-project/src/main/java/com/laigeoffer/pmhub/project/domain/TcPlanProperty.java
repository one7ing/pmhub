package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 测试计划属性定义（测试阶段为系统属性，其余为自定义属性）。
 *
 * @author pmhub
 */
@TableName("tc_plan_property")
@Data
public class TcPlanProperty implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 系统属性固定 stage；自定义属性以 custom_ 开头 */
    private String propKey;

    private String name;

    /** SELECT / TEXT / NUMBER */
    private String propType;

    private String optionsJson;

    /** 1=内置系统属性 */
    private Integer systemFlag;

    private Integer required;

    private Integer enabled;

    private Integer sortNo;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;
}