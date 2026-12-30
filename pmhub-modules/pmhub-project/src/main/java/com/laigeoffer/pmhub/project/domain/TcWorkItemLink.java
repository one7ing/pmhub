package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 测试用例 / 执行结果与项目工作项（需求、任务、缺陷）的关联。
 *
 * @author pmhub
 */
@TableName("tc_work_item_link")
@Data
public class TcWorkItemLink implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** CASE / PLAN_CASE_RESULT */
    private String bizType;

    private String bizId;

    private String workItemId;

    /** REQUIREMENT / TASK / BUG */
    private String workItemType;

    private String createdBy;

    private Date createdTime;
}