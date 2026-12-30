package com.laigeoffer.pmhub.workflow.apply.statemachine;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyEventEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 申报单的状态机。
 * <p>
 * 一共 5 条迁移。这是把审批级数从状态里拆出去之后的结果——
 * 之前是 11 条，因为三个 PENDING_* 各要注册通过/驳回/撤回。
 * 现在只剩一个 PENDING，条数就跟级数彻底无关了：
 * 配 3 级是 5 条，配 5 级还是 5 条。
 * <p>
 * <b>表里没有的组合一律拒绝</b>，所以"辅导员还没审，学院领导点通过"这种越级操作
 * 根本走不到业务代码，在 fire 这一步就被拦掉了。
 * <p>
 * 唯一特殊的是 PENDING + APPROVE：迁移表里目标写 PENDING，
 * 但如果是最后一级，动作会把 ctx.nextStatus 改成 APPROVED，fire() 以它为准。
 * 目标状态不固定，是因为"还有没有下一级"取决于配置，表里写不死。
 *
 * @author pmhub
 */
public final class ApplyStateMachine {

    /** key = 状态名 + ":" + 事件名 */
    private static final Map<String, Transition> TABLE = new LinkedHashMap<>();

    private ApplyStateMachine() {
    }

    private static void register(ApplyStatusEnum from, ApplyEventEnum event, ApplyStatusEnum to,
                                 java.util.function.BiConsumer<ProjectApply, ApprovalContext> action) {
        TABLE.put(from.name() + ":" + event.name(), new Transition(from, event, to, action));
    }

    static {
        // ---------- 入口 ----------
        // 草稿提交、驳回后重提，都是进第一级。第一级是谁由申请人身份算，不由这里写死
        register(ApplyStatusEnum.DRAFT, ApplyEventEnum.SUBMIT,
                ApplyStatusEnum.PENDING, ApplyActions::gotoStartNode);
        register(ApplyStatusEnum.REJECTED, ApplyEventEnum.RESUBMIT,
                ApplyStatusEnum.PENDING, ApplyActions::gotoStartNode);

        // ---------- 通过（一级一级往上走） ----------
        // 目标先写 PENDING，最后一级时由 action 覆盖成 APPROVED
        register(ApplyStatusEnum.PENDING, ApplyEventEnum.APPROVE,
                ApplyStatusEnum.PENDING, ApplyActions::gotoNextNode);

        // ---------- 驳回（任意一级都能驳回，直接结束） ----------
        register(ApplyStatusEnum.PENDING, ApplyEventEnum.REJECT,
                ApplyStatusEnum.REJECTED, ApplyActions::clearNode);

        // ---------- 撤回（申请人自己收回去） ----------
        register(ApplyStatusEnum.PENDING, ApplyEventEnum.WITHDRAW,
                ApplyStatusEnum.DRAFT, ApplyActions::clearNode);
    }

    /**
     * 执行一次状态迁移。
     *
     * @param apply 申报单（只读它的 status / current_node，不在这里改库）
     * @param event 用户点了什么
     * @param ctx   上下文，动作算出来的下一节点写在这里
     * @return 迁移后的新状态
     * @throws ServiceException 当前状态不允许这个事件时抛出
     */
    public static ApplyStatusEnum fire(ProjectApply apply, ApplyEventEnum event, ApprovalContext ctx) {
        ApplyStatusEnum from = ApplyStatusEnum.of(apply.getStatus());
        if (from == null) {
            throw new ServiceException("申报单状态异常：" + apply.getStatus());
        }
        Transition transition = TABLE.get(from.name() + ":" + event.name());
        if (transition == null) {
            // 这句话是要给人看的，直接说清楚现在是什么状态、不能干什么
            throw new ServiceException("当前是【" + from.getLabel() + "】，不能执行【" + event.getLabel() + "】操作");
        }
        if (transition.getAction() != null) {
            transition.getAction().accept(apply, ctx);
        }
        // 动作能覆盖目标状态，见 gotoNextNode 里"最后一级 = 整单通过"的处理
        return ctx.getNextStatus() != null ? ctx.getNextStatus() : transition.getTo();
    }

    /**
     * 判断某个状态下能不能做某个动作，不执行。
     * 前端按钮置灰、后端做前置校验都能用。
     */
    public static boolean canFire(String status, ApplyEventEnum event) {
        ApplyStatusEnum from = ApplyStatusEnum.of(status);
        return from != null && TABLE.containsKey(from.name() + ":" + event.name());
    }

    /**
     * 返回迁移条数，单测里用来确认注册没漏。
     */
    public static int size() {
        return TABLE.size();
    }
}
