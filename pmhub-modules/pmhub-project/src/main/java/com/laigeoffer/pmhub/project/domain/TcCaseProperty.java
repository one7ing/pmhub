package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 用例属性定义（系统属性 + 自定义属性）。
 *
 * @author pmhub
 */
@TableName("tc_case_property")
@Data
public class TcCaseProperty implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String propKey;

    private String name;

    /** TEXT / LONGTEXT / RICHTEXT / USER / SELECT / MULTI_SELECT / DATETIME / NUMBER / SYSTEM */
    private String propType;

    private String optionsJson;

    private Integer systemFlag;

    private Integer required;

    private Integer sortNo;

    private Integer enabled;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 解析后的选项列表，接口直接返回给前端 */
    @TableField(exist = false)
    private List<Object> options;

    /** 引用了该属性的配置名称 */
    @TableField(exist = false)
    private List<String> usedConfigNames;
}