package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 测试计划内的用例（含用例快照与执行结果）。
 * <p>
 * 加入计划时把用例的标题、优先级、类型、模块、步骤整份快照过来，
 * 展示与统计一律读快照、不读 tc_case：
 * 维护人后来改用例或直接删掉用例，都不能让已在执行的计划和历史报告跟着变。
 * caseId 只用于溯源（点回用例库看原用例）。
 * <p>
 * 执行结果也挂在这一点上，不单独建执行记录表——一条用例在一个计划里只执行一次，
 * 分成两张表只会多一层空表。
 *
 * @author pmhub
 */
@TableName("tc_plan_case")
@Data
public class TcPlanCase implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String planId;

    private String caseId;

    private String caseNo;

    private String caseTitle;

    private String priority;

    private String caseType;

    private String moduleName;

    /** [{"action":"","expected":""}] */
    private String stepsJson;

    private Long executorId;

    private String executorName;

    /** NOT_EXECUTED / PASS / FAIL / BLOCKED / SKIPPED */
    private String result;

    private String actualResult;

    private Date executedAt;

    private String remark;

    /** 执行结果备注（失败/阻塞时按配置必填） */
    private String resultRemark;

    /** 实际执行人 ID */
    private Long executedById;

    /** 实际执行人 */
    private String executedByName;

    private Integer sortNo;

    private Date createdTime;

    /** 步骤明细，由 steps_json 解析得到，不落库到单独列 */
    @TableField(exist = false)
    private List<TestStepDTO> steps;
}

