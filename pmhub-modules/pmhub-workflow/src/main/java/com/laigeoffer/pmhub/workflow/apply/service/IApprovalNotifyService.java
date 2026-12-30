package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;

/**
 * 审批通知。
 * <p>
 * 审批层负责按业务类型组装标题和正文，再调用通用通知服务；
 * 通知失败不能影响审批结果。
 *
 * @author pmhub
 */
public interface IApprovalNotifyService {

    /**
     * 通知当前节点审批人有待办。
     *
     * @param apply      申报单
     * @param approverId 审批人 id
     * @param nodeName   当前节点名称
     */
    void notifyTodo(ProjectApply apply, Long approverId, String nodeName);

    /**
     * 通知申请人申报被驳回。
     *
     * @param apply   申报单
     * @param comment 驳回原因
     */
    void notifyReject(ProjectApply apply, String comment);

    /**
     * 通知申请人申报已通过全部审批。
     *
     * @param apply 申报单
     */
    void notifyPass(ProjectApply apply);
}