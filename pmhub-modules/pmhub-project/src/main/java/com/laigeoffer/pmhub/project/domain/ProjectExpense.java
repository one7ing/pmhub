package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目支出记录。
 * <p>
 * 科目用 item_code 存（五种固定科目见 ProjectExpenseItemEnum），没有单独的科目预算表。
 * 理由：科目既然是固定五类，建表就是给每个项目复制五行常量；而"每个科目分多少预算"
 * 目前没有这个需求——项目预算总额在 pmhub_project.budget 就够。
 * 等真需要按科目编预算时再加，那时加表也不会影响已有支出数据（按 item_code 汇总即可）。
 * <p>
 * 金额一律 decimal(12,2) + BigDecimal，不用 double：
 * 0.1 + 0.2 在 double 里是 0.30000000000000004，几笔加起来对不上总额时很难查。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_project_expense")
public class ProjectExpense implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String projectId;

    /** 科目：EQUIPMENT/MATERIAL/TEST/TRAVEL/OTHER */
    private String itemCode;

    private BigDecimal amount;

    private Date expenseDate;

    private Long handlerId;

    private String handlerName;

    private String remark;

    private String createdBy;

    private Date createdTime;

    @TableLogic
    private Integer deleted;
}
