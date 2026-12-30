package com.laigeoffer.pmhub.api.workflow.domain;

import java.io.Serializable;

/**
 * 审批轨迹里的一行，对应 pmhub_approval_node 的一条快照。
 * <p>
 * 时间用 String 而不是 Date：这条链路是 workflow → project 的跨服务调用，
 * 用 Date 会多一次序列化/反序列化，时区和格式都容易出岔子；
 * 报告里只需要"yyyy-MM-dd HH:mm:ss"这一种展示形态，直接在源头定死更省事。
 * <p>
 * 这个模块没有引入 lombok（和 pmhub-api 下其他 DTO 保持一致），访问器手写。
 *
 * @author pmhub
 */
public class ApprovalTraceDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 第几轮提交，驳回重交会 +1 */
    private Integer round;

    /** 第几级：1 辅导员 / 2 学院 / 3 学校 */
    private Integer seq;

    /** 节点名称，如「学院审核」 */
    private String nodeName;

    /** 审批人姓名快照 */
    private String approverName;

    /** 处理状态：0 待审 / 1 通过 / 2 驳回 / 3 跳过 / 4 撤回 */
    private Integer status;

    /** 状态中文名，报告里直接印，不再前端翻译 */
    private String statusName;

    /** 审批意见，可为空 */
    private String comment;

    /** 处理时间，未处理时为空 */
    private String handleTime;

    public Integer getRound() {
        return round;
    }

    public void setRound(Integer round) {
        this.round = round;
    }

    public Integer getSeq() {
        return seq;
    }

    public void setSeq(Integer seq) {
        this.seq = seq;
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
    }

    public String getApproverName() {
        return approverName;
    }

    public void setApproverName(String approverName) {
        this.approverName = approverName;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getHandleTime() {
        return handleTime;
    }

    public void setHandleTime(String handleTime) {
        this.handleTime = handleTime;
    }
}
