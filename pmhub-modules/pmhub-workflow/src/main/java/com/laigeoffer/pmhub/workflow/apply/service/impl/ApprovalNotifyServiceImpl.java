package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalNotifyService;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyRequest;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 审批通知实现：组装审批业务文案，调用通用通知服务。
 * <p>
 * 通用通知层不识别具体申报类型，所有标题正文都在这里按申报类型生成。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalNotifyServiceImpl implements IApprovalNotifyService {

    /** 业务类型：待办 */
    private static final String BIZ_TODO = "APPLY_TODO";

    /** 业务类型：驳回 */
    private static final String BIZ_REJECT = "APPLY_REJECT";

    /** 业务类型：通过 */
    private static final String BIZ_PASS = "APPLY_PASS";

    /** 申报类型：项目申报 */
    private static final String TYPE_PROJECT_APPLY = "PROJECT_APPLY";

    /** 申报类型：预算申报 */
    private static final String TYPE_BUDGET_APPLY = "BUDGET_APPLY";

    /** 默认申报类型文案 */
    private static final String TYPE_DEFAULT = "审批申报";

    /** 通用通知服务 */
    private final INotifyService notifyService;

    /**
     * 通知审批人处理当前节点待办。
     *
     * @param apply      申报单
     * @param approverId 审批人 id
     * @param nodeName   节点名称
     */
    @Override
    public void notifyTodo(ProjectApply apply, Long approverId, String nodeName) {
        try {
            // 必要参数缺失时不发送通知
            if (apply == null || StringUtils.isBlank(apply.getId())
                    || approverId == null || StringUtils.isBlank(nodeName)) {
                return;
            }
            String typeLabel = resolveTypeLabel(apply.getTypeCode());
            String title = "【待办】有一份" + typeLabel + "待您审核";
            String content = typeLabel + "【" + resolveBizTitle(apply) + "】已流转到「"
                    + nodeName + "」，请及时处理。";
            // 审批人姓名这里没有，发件箱发送前解析邮箱时会补
            send(apply, approverId, null, BIZ_TODO, title, content);
        } catch (Exception e) {
            log.error("[审批通知] 待办通知发送失败 applyId={}, approverId={}",
                    apply == null ? null : apply.getId(), approverId, e);
        }
    }

    /**
     * 通知申请人审批被驳回。
     *
     * @param apply   申报单
     * @param comment 驳回原因
     */
    @Override
    public void notifyReject(ProjectApply apply, String comment) {
        try {
            // 没有发起人时无法通知
            if (apply == null || StringUtils.isBlank(apply.getId()) || apply.getLeaderId() == null) {
                return;
            }
            String typeLabel = resolveTypeLabel(apply.getTypeCode());
            String reason = StringUtils.isBlank(comment) ? "未填写原因" : comment;
            String title = "【驳回】您的" + typeLabel + "被驳回";
            String content = typeLabel + "【" + resolveBizTitle(apply) + "】未通过审核，原因："
                    + reason + "。请修改后重新提交。";
            send(apply, apply.getLeaderId(), apply.getLeaderName(), BIZ_REJECT, title, content);
        } catch (Exception e) {
            log.error("[审批通知] 驳回通知发送失败 applyId={}",
                    apply == null ? null : apply.getId(), e);
        }
    }

    /**
     * 通知申请人审批已通过。
     *
     * @param apply 申报单
     */
    @Override
    public void notifyPass(ProjectApply apply) {
        try {
            // 没有发起人时无法通知
            if (apply == null || StringUtils.isBlank(apply.getId()) || apply.getLeaderId() == null) {
                return;
            }
            String typeLabel = resolveTypeLabel(apply.getTypeCode());
            String title = "【通过】您的" + typeLabel + "已通过";
            String content = typeLabel + "【" + resolveBizTitle(apply) + "】已通过全部审批。";
            send(apply, apply.getLeaderId(), apply.getLeaderName(), BIZ_PASS, title, content);
        } catch (Exception e) {
            log.error("[审批通知] 通过通知发送失败 applyId={}",
                    apply == null ? null : apply.getId(), e);
        }
    }

    /**
     * 组装通用通知请求并发送，异常只记录不向外抛出。
     *
     * @param apply        申报单
     * @param receiverId   接收人 id
     * @param receiverName 接收人姓名
     * @param bizType      业务类型
     * @param title        标题
     * @param content      正文
     */
    private void send(ProjectApply apply, Long receiverId, String receiverName,
                      String bizType, String title, String content) {
        try {
            NotifyRequest request = new NotifyRequest();
            request.setBizType(bizType);
            request.setBizId(apply.getId());
            request.setRound(apply.getRound() == null ? 1 : apply.getRound());
            request.setReceiverId(receiverId);
            request.setReceiverName(receiverName);
            request.setTitle(title);
            request.setContent(content);
            notifyService.send(request);
        } catch (Exception e) {
            log.error("[审批通知] 通知发送失败 applyId={}, receiverId={}, bizType={}",
                    apply.getId(), receiverId, bizType, e);
        }
    }

    /**
     * 将申报类型编码转为通知文案中的类型名称。
     *
     * @param typeCode 申报类型编码
     * @return 类型名称
     */
    private String resolveTypeLabel(String typeCode) {
        if (TYPE_PROJECT_APPLY.equals(typeCode)) {
            return "项目申报";
        }
        if (TYPE_BUDGET_APPLY.equals(typeCode)) {
            return "预算申报";
        }
        return TYPE_DEFAULT;
    }

    /**
     * 取申报单展示名称，按统一标题、项目名称、编号、id 依次兜底。
     *
     * @param apply 申报单
     * @return 展示名称
     */
    private String resolveBizTitle(ProjectApply apply) {
        if (StringUtils.isNotBlank(apply.getTitle())) {
            return apply.getTitle();
        }
        if (StringUtils.isNotBlank(apply.getProjectName())) {
            return apply.getProjectName();
        }
        if (StringUtils.isNotBlank(apply.getApplyNo())) {
            return apply.getApplyNo();
        }
        return apply.getId();
    }
}