package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批轨迹里的一条（一人一行）。
 * <p>
 * 同节点多人会返回多行，前端按 round + seq 分组展示；
 * nodeStatus 是该节点由本组多行推导出的整体状态，前端只展示不重复推导。
 *
 * @author pmhub
 */
@Data
public class TimelineVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 第几轮。被驳回重交会有第 2、3 轮，前端按轮分组展示 */
    private Integer round;

    private Integer seq;

    private String nodeCode;

    private String nodeName;

    /** 节点多人模式快照：0 单人 1 会签 2 或签 3 依次 */
    private Integer multiMode;

    /** 节点内顺序，从 1 开始 */
    private Integer approverOrder;

    private Long approverId;

    private String approverName;

    /** 个人审批行状态：0 待处理 1 已通过 2 已驳回 3 已取消 4 已跳过 5 等待中 6 未开始 */
    private Integer status;

    /** 状态中文名 */
    private String statusLabel;

    /** 节点整体状态：REJECTED/PASSED/PROCESSING/NOT_STARTED/CANCELED */
    private String nodeStatus;

    /** 节点整体状态中文名 */
    private String nodeStatusLabel;

    private String comment;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handleTime;

    /** 节点生成时间，前端可以用它算「这一级等了多久」 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
}