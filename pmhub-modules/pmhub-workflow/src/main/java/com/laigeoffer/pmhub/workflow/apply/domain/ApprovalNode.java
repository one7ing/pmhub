package com.laigeoffer.pmhub.workflow.apply.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 审批节点流水。
 * <p>
 * 一次提交生成三条（三级审批），之后只 update 不 delete，
 * 所以这张表本身就是「谁在什么时候、对哪一级、给了什么意见」的完整证据链。
 * 库里没有 act_* 那 52 张表了，查审批轨迹只需要 select 这一张。
 * <p>
 * round 字段一定要有：驳回重交后 round + 1，生成新的一组三条，
 * 旧的留着。没有它，同一张单子会出现两套三级节点，查历史就分不清哪轮是哪轮。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_approval_node")
public class ApprovalNode implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 所属申报单 */
    private String applyId;

    /** 第几轮提交 */
    private Integer round;

    /** 第几级：1 辅导员 / 2 学院 / 3 学校 */
    private Integer seq;

    /** 节点编码：COUNSELOR / COLLEGE / SCHOOL */
    private String nodeCode;

    /** 节点名称，下发给前端直接展示 */
    private String nodeName;

    /** 节点多人模式快照：0 单人 1 会签 2 或签 3 依次 */
    private Integer multiMode;

    /** 节点内审批人顺序，从 1 开始（按 user_id 升序） */
    private Integer approverOrder;

    /** 这一级的审批人 user_id */
    private Long approverId;

    /** 审批人姓名快照，防止人员调岗后历史记录显示错人 */
    private String approverName;

    /** 处理状态，见 {@link com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum} */
    private Integer status;

    /** 审批意见。驳回时必填，通过时可选 */
    private String comment;

    /** 处理时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handleTime;

    /** 节点生成时间，用来算「这一级等了多久」 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
}
