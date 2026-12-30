package com.laigeoffer.pmhub.workflow.apply.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批类型与流程定义（一行代表一类审批及其流程）。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_approval_flow")
public class ApprovalFlow implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 类型编码，业务代码按它取配置，同时也是表单类型的唯一标识 */
    private String flowKey;

    private String flowName;

    /** 0 启用 1 停用，沿用若依的约定 */
    private Integer status;

    private String remark;

    /** 表单字段定义 JSON 字符串 */
    private String formSchema;

    /** 终审通过后动作 */
    private String postAction;

    /** 终审动作参数 JSON 字符串 */
    private String postConfig;

    /** 1 内置类型（不可删、表单与动作不可改） */
    private Integer builtIn;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;
}