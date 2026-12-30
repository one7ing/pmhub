package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.Map;

/**
 * 测试计划。
 * <p>
 * caseTotal / caseExecuted / passRate 是冗余字段，每次执行后由 Service 重算写回：
 * 列表页要按通过率排序、要显示 x/y，实时 count 会让列表接口变成 N 次统计。
 * <p>
 * 状态流转规则在 <code>TestPlanServiceImpl#recount</code> 里集中处理：
 * 从未执行到有执行变「进行中」，全部执行完变「已完成」。
 *
 * @author pmhub
 */
@TableName("tc_plan")
@Data
public class TcPlan implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String projectId;

    private String name;

    private Long ownerId;

    private String ownerName;

    /** 负责人 ID JSON 数组 */
    private String ownerIds;

    /** 负责人展示名（顿号分隔） */
    private String ownerNames;

    /** UNIT单元 / INTEGRATION集成 / SYSTEM系统 / RELEASE验收 / REGRESSION回归 */
    private String stage;

    private Date startDate;

    private Date endDate;

    /** NOT_STARTED / IN_PROGRESS / DONE */
    private String status;

    private Integer caseTotal;

    private Integer caseExecuted;

    private BigDecimal passRate;

    private String remark;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 列表页用的结果分布：通过/失败/阻塞/跳过/未执行，不落库 */
    @TableField(exist = false)
    private Map<String, Integer> distribution;
}

