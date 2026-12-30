package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustResultVO;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 申报单列表/详情视图。
 * <p>
 * 比实体多三个字段：statusLabel（给人看的状态名）、
 * currentNodeName、currentApproverName（"现在卡在谁那儿"）。
 * 这三个都是拼出来的，不落库——落库就要保证同步，不如每次查的时候现算。
 *
 * @author pmhub
 */
@Data
public class ApplyVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String applyNo;

    /** 审批类型编码，对应流程 flow_key */
    private String typeCode;

    /** 审批类型名称 */
    private String typeName;

    /** 列表统一标题 */
    private String title;

    /** 关联业务项目 id（预算申报） */
    private String bizProjectId;

    /** 关联项目名称快照（预算申报） */
    private String bizProjectName;

    /** 动态表单填写值（详情才填） */
    private Map<String, Object> formData;

    /** 保存时的表单结构快照 JSON（详情才填） */
    private String formSchemaSnapshot;

    /** 详情查询临时承载 form_data 原文，不直接输出给前端 */
    @JsonIgnore
    private String formDataJson;

    /** 终审后动作 */
    private String postAction;

    /** 预算申报落地结果（仅预算累加类申报详情填充，未落地时为空） */
    private BudgetAdjustResultVO budgetAdjust;

    private String projectName;

    private String description;

    private Long collegeId;

    private String collegeName;

    private Long leaderId;

    private String leaderName;

    private String memberJson;

    private BigDecimal budget;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date beginTime;

    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date endTime;

    private String attachmentIds;

    /** 状态 code */
    private String status;

    /** 状态中文名，前端直接展示 */
    private String statusLabel;

    private String currentNode;

    /** 当前节点中文名 */
    private String currentNodeName;

    private Long currentApproverId;

    /** 当前审批人姓名，按 current_approver_id 从快照表取 */
    private String currentApproverName;

    /** 待办：当前登录人在本轮当前节点的快照行 id */
    private String myTaskId;

    /** 待办：当前节点名称 */
    private String nodeName;

    /** 待办：当前节点多人模式快照：0 单人 1 会签 2 或签 3 依次 */
    private Integer multiMode;

    /** 待办：到达当前审批人的时间（该行生成时间） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date arriveAt;

    /** 详情：当前登录人是否可以审批这张单子 */
    private Boolean canApprove;

    /** 详情：当前登录人在本轮当前节点的审批行状态，无行则为空 */
    private Integer myTaskStatus;

    private Integer round;

    private String projectId;

    private String lastComment;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date submittedTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishedTime;

    private String createdBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    /** 附件列表，详情接口单独查出，列表接口不填 */
    private List<ApplyFileVO> files;
}
