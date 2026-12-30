package com.laigeoffer.pmhub.workflow.apply.statemachine;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;

/**
 * 状态迁移时要执行的动作。
 * <p>
 * 动作只做目标节点和状态的拼装，具体节点与审批人都由 Service 按快照算好放进上下文。
 * 这样状态机本身不依赖配置、不依赖快照表，审批引擎只把状态合法性交给它判断。
 *
 * @author pmhub
 */
public final class ApplyActions {

    private ApplyActions() {
    }

    /**
     * 去起始节点：草稿提交或驳回后重提，进入本轮首节点。
     *
     * @param apply 申报单
     * @param ctx   上下文
     */
    public static void gotoStartNode(ProjectApply apply, ApprovalContext ctx) {
        if (ctx.getStartNode() == null) {
            throw new ServiceException("没有可用的审批节点，请检查审批流配置");
        }
        ctx.gotoNode(ctx.getStartNode());
        ctx.setNextStatus(ApplyStatusEnum.PENDING);
    }

    /**
     * 去下一节点：调用方已把目标节点放进 ctx.nextNode。
     * 目标节点为空表示没有下一级，整单通过。
     *
     * @param apply 申报单
     * @param ctx   上下文
     */
    public static void gotoNextNode(ProjectApply apply, ApprovalContext ctx) {
        ctx.gotoNode(ctx.getNextNode());
        ctx.setNextStatus(ctx.getNextNode() == null ? ApplyStatusEnum.APPROVED : ApplyStatusEnum.PENDING);
    }

    /**
     * 清空节点：驳回、撤回时用，主表不再保留当前节点和当前审批人。
     *
     * @param apply 申报单
     * @param ctx   上下文
     */
    public static void clearNode(ProjectApply apply, ApprovalContext ctx) {
        ctx.finish();
    }
}