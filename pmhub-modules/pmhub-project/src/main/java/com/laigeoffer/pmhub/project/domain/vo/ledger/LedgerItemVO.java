package com.laigeoffer.pmhub.project.domain.vo.ledger;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目台账的一方汇总行：项目基本信息、工作项完成情况、经费执行情况与周期。
 *
 * @author pmhub
 */
@Data
public class LedgerItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String projectId;

    private String projectCode;

    private String projectName;

    private String leaderName;

    private Long collegeId;

    private String collegeName;

    /** 经费预算，NULL 按 0 处理 */
    private BigDecimal budget;

    /** 已支出合计，无支出记录时为 0 */
    private BigDecimal spent;

    /** 预算执行率（%），预算为 0 时为 0 */
    private BigDecimal executeRate;

    /** 执行阶段：1 进行中（含历史 2 中期已通过）、3 已结项、9 已终止 */
    private Integer runStage;

    private String runStageName;

    /** 完成度（%）：有工作项时按工作项完成率，无工作项时保留项目阶段进度 */
    private BigDecimal progress;

    /** 工作项总数 */
    private Integer workItemTotal;

    /** 已完成工作项数 */
    private Integer workItemDone;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date beginTime;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date endTime;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date planFinishTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishTime;
}