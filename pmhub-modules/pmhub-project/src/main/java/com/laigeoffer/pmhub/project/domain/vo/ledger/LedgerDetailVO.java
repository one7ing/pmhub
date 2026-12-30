package com.laigeoffer.pmhub.project.domain.vo.ledger;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目详情「台账」Tab 的只读摘要：进度、工作项完成、周期与预算执行。
 *
 * @author pmhub
 */
@Data
public class LedgerDetailVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String projectId;

    private String projectCode;

    private String projectName;

    private String description;

    private String leaderName;

    private Long collegeId;

    private String collegeName;

    private BigDecimal budget;

    private BigDecimal spent;

    private BigDecimal executeRate;

    private Integer runStage;

    private String runStageName;

    private BigDecimal progress;

    private Integer workItemTotal;

    private Integer workItemDone;

    /**
     * 当前用户能不能参与项目执行（任务、文件、成员）。
     * 负责人/成员/导师/系统管理员为 true，其余只读。
     */
    private Boolean canEdit;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date beginTime;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date endTime;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date planFinishTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
}