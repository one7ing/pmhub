package com.laigeoffer.pmhub.workflow.apply.statemachine;

import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import lombok.Data;

/**
 * 状态机执行过程中传递的上下文。
 * <p>
 * 状态机是纯内存的：只根据调用方传入的快照节点决定目标状态，不查配置、不碰数据库。
 * 需要落库的下一节点、下一审批人先放在这里，由 Service 统一写库。
 *
 * @author pmhub
 */
@Data
public class ApprovalContext {

    /** 提交时使用的首节点（来自本次展开的快照计划） */
    private ApprovalFlowNode startNode;

    /** 执行完动作后的目标节点；为空表示流程结束 */
    private ApprovalFlowNode nextNode;

    /** 目标节点的当前待处理审批人；流程结束或整单驳回时为空 */
    private Long nextApproverId;

    /** 目标节点的当前待处理审批人姓名 */
    private String nextApproverName;

    /** 动作算出来的目标状态，fire() 优先使用它 */
    private ApplyStatusEnum nextStatus;

    /**
     * 走到某个节点：只记录目标节点，审批人由调用方按快照计算后设置。
     *
     * @param node 目标节点
     */
    public void gotoNode(ApprovalFlowNode node) {
        this.nextNode = node;
    }

    /** 流程结束（通过、驳回或撤回） */
    public void finish() {
        this.nextNode = null;
        this.nextApproverId = null;
        this.nextApproverName = null;
    }
}