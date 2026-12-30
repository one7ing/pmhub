package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目预算调整记录，对应 pmhub_project_budget_adjust。
 * <p>
 * 每条记录由一张预算申报单终审通过后生成，apply_id 唯一，保证同一张申报单只累加一次。
 *
 * @author pmhub
 */
@TableName("pmhub_project_budget_adjust")
@Data
public class ProjectBudgetAdjust implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 关联项目 id */
    private String projectId;

    /** 预算申报单 id，唯一键幂等依据 */
    private String applyId;

    /** 预算申报编号，便于排查 */
    private String applyNo;

    /** 本次调整金额 */
    private BigDecimal amount;

    /** 调整前项目预算 */
    private BigDecimal beforeBudget;

    /** 调整后项目预算 */
    private BigDecimal afterBudget;

    /** 调整方式，目前仅 ADD */
    private String adjustMode;

    /** 创建人 */
    private String createdBy;

    /** 创建时间 */
    private Date createdTime;
}