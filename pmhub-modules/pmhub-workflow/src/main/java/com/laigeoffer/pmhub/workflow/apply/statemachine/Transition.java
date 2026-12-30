package com.laigeoffer.pmhub.workflow.apply.statemachine;

import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyEventEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.function.BiConsumer;

/**
 * 状态迁移表里的一行：(从哪个状态, 来了什么事件) -> 去哪个状态，顺便做什么。
 * <p>
 * action 允许为空，表示"只改状态，不需要算下一节点"，
 * 比如草稿的撤回，状态还在草稿，什么都不用动。
 *
 * @author pmhub
 */
@Data
@AllArgsConstructor
public class Transition {

    private ApplyStatusEnum from;

    private ApplyEventEnum event;

    private ApplyStatusEnum to;

    /**
     * 迁移时执行的动作。
     * 只做内存里的计算（算下一节点、取下一审批人），不写库——
     * 写库统一放在 Service 里，一个事务，失败了整体回滚。
     */
    private BiConsumer<ProjectApply, ApprovalContext> action;
}
