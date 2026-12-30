package com.laigeoffer.pmhub.workflow.apply.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApproveDTO;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyEventEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.MultiModeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.landing.service.IApplyLandingDispatchService;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApprovalPlan;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApproverResolver;
import com.laigeoffer.pmhub.workflow.apply.statemachine.ApplyStateMachine;
import com.laigeoffer.pmhub.workflow.apply.statemachine.ApprovalContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 申报审批引擎：提交、通过、驳回、撤回。
 * <p>
 * 统一并发协议：四个写操作在事务内都先执行
 * {@code SELECT ... FROM pmhub_apply WHERE id = ? FOR UPDATE} 锁住主表行，
 * 再当前读本轮快照行、做条件更新，最后更新主表状态后提交释放锁。
 * 同一张单据的所有写请求因此在数据库层串行，快照表的条件更新只做状态校验、
 * 幂等和防漏锁兜底，不承担跨行并发控制。
 * <p>
 * 节点快照一人一行，节点整体状态由同一节点多行推导；审批推进只读本轮快照，
 * 不再读取当前流程配置，管理员中途改流程不影响在途单据。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplyApprovalService {

    /** 快照节点模式：单人（配置里只有 1 人时统一写 0） */
    private static final int MODE_SINGLE = 0;

    /** 等待中/未开始的初始状态见 {@link NodeHandleStatusEnum} */
    private static final int STATUS_PENDING = NodeHandleStatusEnum.PENDING.getCode();
    private static final int STATUS_PASS = NodeHandleStatusEnum.PASS.getCode();
    private static final int STATUS_WAITING = NodeHandleStatusEnum.WAITING.getCode();
    private static final int STATUS_NOT_STARTED = NodeHandleStatusEnum.NOT_STARTED.getCode();

    private final ProjectApplyMapper applyMapper;
    private final ApprovalNodeMapper nodeMapper;
    private final ApproverResolver approverResolver;
    private final IApprovalNotifyService notifyService;
    private final IApplyLandingDispatchService landingDispatchService;
    /** 提交前严格校验动态表单与预算字段 */
    private final ApplyFormService applyFormService;

    // ==================================================================
    // 提交
    // ==================================================================

    /**
     * 提交申报：锁主表、按启用流程展开快照、初始化首节点、推进主表。
     * <p>
     * 提交 DTO 只保留接口兼容，不再读取其中任何审批人字段；审批人完全由流程配置决定。
     *
     * @param id  申报单 id
     * @param dto 兼容入参，审批人字段会被忽略
     */
    @Transactional(rollbackFor = Exception.class)
    public void submit(String id, ApplySubmitDTO dto) {
        LoginUser me = currentLoginUser();
        // 1. 锁主表行，同一张单子的重复提交在这里被串行化
        ProjectApply apply = lockApply(id);
        // 2. 只允许申请人本人提交
        if (!Objects.equals(me.getUserId(), apply.getLeaderId())) {
            throw new ServiceException("只能提交自己的申报");
        }
        // 3. 只允许草稿或已驳回状态提交；撤回后也是草稿，但已有快照行需要进入下一轮
        String status = apply.getStatus();
        boolean rejected = ApplyStatusEnum.REJECTED.getCode().equals(status);
        if (!ApplyStatusEnum.DRAFT.getCode().equals(status) && !rejected) {
            ApplyStatusEnum from = ApplyStatusEnum.of(status);
            throw new ServiceException("当前是【" + (from == null ? status : from.getLabel()) + "】，不能重复提交");
        }

        // 4. 按保存时的动态表单结构严格校验必填与格式，预算单还会复核关联项目
        applyFormService.validateForSubmit(apply);

        // 5. 按当前启用流程一次性解析所有节点审批人，生成快照计划
        ApprovalPlan plan = approverResolver.resolveSnapshot(apply.getTypeCode());
        ApprovalPlan.NodePlan firstNode = plan.getNodes().get(0);

        // 5. 轮次：该单已有快照（驳回重提 / 撤回后重提）则 +1，旧轮次全部保留
        long existingRows = nodeMapper.selectCount(new LambdaQueryWrapper<ApprovalNode>()
                .eq(ApprovalNode::getApplyId, apply.getId()));
        int oldRound = apply.getRound() == null ? 1 : apply.getRound();
        int round = existingRows > 0 ? oldRound + 1 : 1;

        // 6. 一人一行写入本轮快照
        Date now = new Date();
        createSnapshotRows(apply.getId(), round, plan, now);

        // 7. 通过状态机校验并得到目标状态（草稿提交 / 驳回后重提）
        ApprovalContext ctx = new ApprovalContext();
        ctx.setStartNode(toFlowNode(firstNode));
        ctx.setNextApproverId(firstPendingUserId(firstNode));
        ctx.setNextApproverName(firstPendingUserName(firstNode));
        ApplyEventEnum event = rejected ? ApplyEventEnum.RESUBMIT : ApplyEventEnum.SUBMIT;
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, event, ctx);

        // 8. 推进主表：首次提交记提交时间，重提保留原提交时间
        Date submittedTime = apply.getSubmittedTime() == null ? now : null;
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                firstNode.getNodeCode(), ctx.getNextApproverId(), null, null, round, submittedTime);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setRound(round);
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(firstNode.getNodeCode());
        apply.setCurrentApproverId(ctx.getNextApproverId());
        apply.setVersion(version + 1);
        if (submittedTime != null) {
            apply.setSubmittedTime(submittedTime);
        }

        // 9. 事务提交后通知首节点所有待处理审批人（依次审批只有 order=1 待处理）
        List<Long> firstNotifyIds = firstPendingNotifyIds(firstNode);
        String nodeName = firstNode.getNodeName();
        runAfterCommitSafely(() -> notifyTodoSafely(apply, firstNotifyIds, nodeName));
    }

    // ==================================================================
    // 通过
    // ==================================================================

    /**
     * 通过当前节点本人的待处理行，并按节点多人模式推进。
     *
     * @param id  申报单 id
     * @param dto 审批意见（可空）
     */
    @Transactional(rollbackFor = Exception.class)
    public void approve(String id, ApproveDTO dto) {
        LoginUser me = currentLoginUser();
        // 1. 锁主表，校验单据状态
        ProjectApply apply = lockApply(id);
        requireEventAllowed(apply, ApplyEventEnum.APPROVE);
        String currentNode = requireCurrentNode(apply);
        Integer round = apply.getRound() == null ? 1 : apply.getRound();

        // 2. 当前读本轮全部快照行，找本人当前节点的待处理行
        List<ApprovalNode> roundRows = nodeMapper.selectRoundRowsForUpdate(apply.getId(), round);
        List<ApprovalNode> nodeRows = rowsOfNode(roundRows, currentNode);
        ApprovalNode mine = findPendingMineRow(nodeRows, me.getUserId());
        if (mine == null) {
            throw buildNotAllowedException(roundRows, nodeRows, me.getUserId());
        }

        // 3. 条件更新本人行：必须是待处理才能改，影响 0 行直接回滚
        String comment = dto == null ? null : dto.getComment();
        int updated = nodeMapper.passIfPending(mine.getId(), me.getUserId(), comment);
        if (updated == 0) {
            throw new ServiceException("该节点已处理，请刷新后重试");
        }
        mine.setStatus(STATUS_PASS);
        mine.setComment(comment);
        mine.setHandleTime(new Date());

        // 4. 按快照里记录的多人模式决定留节点还是节点通过
        int mode = mine.getMultiMode() == null ? MODE_SINGLE : mine.getMultiMode();
        if (mode == MultiModeEnum.SEQUENTIAL.getCode()) {
            ApprovalNode nextWaiting = findNextWaitingRow(nodeRows, mine.getApproverOrder());
            if (nextWaiting != null) {
                // 依次审批：激活下一个等待中的行，主表仍停在当前节点
                int activated = nodeMapper.activateWaiting(nextWaiting.getId());
                if (activated == 0) {
                    throw new ServiceException("操作冲突，请刷新后重试");
                }
                saveStayOnNode(apply, mine, nextWaiting.getApproverId(), comment);
                Long nextId = nextWaiting.getApproverId();
                String nodeName = mine.getNodeName();
                runAfterCommitSafely(() -> notifyTodoSafely(apply,
                        java.util.Collections.singletonList(nextId), nodeName));
                return;
            }
        } else if (mode == MultiModeEnum.COUNTERSIGN.getCode()) {
            // 会签：有人还没通过就留在当前节点，只刷新主表的当前审批人
            boolean allPassed = allPassed(nodeRows);
            if (!allPassed) {
                ApprovalNode nextPending = findFirstPendingRow(nodeRows);
                if (nextPending == null) {
                    throw new ServiceException("该节点已处理，请刷新后重试");
                }
                saveStayOnNode(apply, mine, nextPending.getApproverId(), comment);
                return;
            }
        } else if (mode == MultiModeEnum.ANY.getCode()) {
            // 或签：一人通过后取消同节点其余待处理行
            nodeMapper.cancelOtherPending(apply.getId(), round, currentNode, mine.getId());
        }
        // 单人节点无需额外判断，本人通过即节点通过

        // 5. 节点通过：从本轮快照里找下一个 seq 的节点
        ApprovalNode nextNodeRow = findNextNodeRow(roundRows, mine.getSeq());
        if (nextNodeRow == null) {
            // 6. 没有下一节点：整单通过
            finishApproved(apply, comment);
            return;
        }
        // 7. 有下一节点：激活下一节点并推进主表
        activateNextNodeAndAdvance(apply, roundRows, nextNodeRow, comment);
    }

    // ==================================================================
    // 驳回
    // ==================================================================

    /**
     * 驳回：任一节点任一人驳回则整单驳回，并取消本轮其余未处理行。
     *
     * @param id  申报单 id
     * @param dto 驳回原因（必填）
     */
    @Transactional(rollbackFor = Exception.class)
    public void reject(String id, ApproveDTO dto) {
        LoginUser me = currentLoginUser();
        // 驳回原因必填，先于数据库写操作校验，避免无意义加锁
        if (dto == null || StringUtils.isBlank(dto.getComment())) {
            throw new ServiceException("请填写驳回原因");
        }
        ProjectApply apply = lockApply(id);
        requireEventAllowed(apply, ApplyEventEnum.REJECT);
        String currentNode = requireCurrentNode(apply);
        Integer round = apply.getRound() == null ? 1 : apply.getRound();

        // 当前读本轮快照，必须本人当前节点存在待处理行
        List<ApprovalNode> roundRows = nodeMapper.selectRoundRowsForUpdate(apply.getId(), round);
        List<ApprovalNode> nodeRows = rowsOfNode(roundRows, currentNode);
        ApprovalNode mine = findPendingMineRow(nodeRows, me.getUserId());
        if (mine == null) {
            throw buildNotAllowedException(roundRows, nodeRows, me.getUserId());
        }

        // 条件更新本人行为已驳回
        String comment = dto.getComment();
        int updated = nodeMapper.rejectIfPending(mine.getId(), me.getUserId(), comment);
        if (updated == 0) {
            throw new ServiceException("该节点已处理，请刷新后重试");
        }
        // 取消本轮其余未处理行（待处理 / 等待中 / 未开始），已驳回行不受影响
        nodeMapper.cancelRoundPending(apply.getId(), round);

        // 状态机计算目标状态（PENDING -> REJECTED），并清空当前节点与审批人
        ApprovalContext ctx = new ApprovalContext();
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, ApplyEventEnum.REJECT, ctx);
        Date now = new Date();
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                null, null, comment, now, null, null);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(null);
        apply.setCurrentApproverId(null);
        apply.setLastComment(comment);
        apply.setFinishedTime(now);
        apply.setVersion(version + 1);

        // 事务提交后通知申请人，不触发终审后动作
        runAfterCommitSafely(() -> notifyRejectSafely(apply, comment));
    }

    // ==================================================================
    // 撤回
    // ==================================================================

    /**
     * 申请人撤回：取消本轮所有未处理行，主表回到草稿；round 不变，重提时 +1。
     *
     * @param id 申报单 id
     */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(String id) {
        LoginUser me = currentLoginUser();
        ProjectApply apply = lockApply(id);
        if (!Objects.equals(me.getUserId(), apply.getLeaderId())) {
            throw new ServiceException("只能撤回自己的申报");
        }
        // 状态机校验只有审批中才能撤回
        requireEventAllowed(apply, ApplyEventEnum.WITHDRAW);
        Integer round = apply.getRound() == null ? 1 : apply.getRound();
        // 本轮待处理 / 等待中 / 未开始统一取消，审批人的待办立即消失
        nodeMapper.cancelRoundPending(apply.getId(), round);

        ApprovalContext ctx = new ApprovalContext();
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, ApplyEventEnum.WITHDRAW, ctx);
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                null, null, "申请人已撤回", null, null, null);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(null);
        apply.setCurrentApproverId(null);
        apply.setVersion(version + 1);
    }

    // ==================================================================
    // 快照生成与推进辅助
    // ==================================================================

    /**
     * 生成这一轮全部节点的快照行（一人一行）。
     * <p>
     * 首节点：依次审批仅 order=1 待处理，其余等待中；其他模式全部待处理。
     * 后续节点：全部未开始，等前面节点通过后再按模式激活。
     *
     * @param applyId 申报单 id
     * @param round   轮次
     * @param plan    节点与审批人计划
     * @param now     生成时间
     */
    private void createSnapshotRows(String applyId, int round, ApprovalPlan plan, Date now) {
        for (int nodeIndex = 0; nodeIndex < plan.getNodes().size(); nodeIndex++) {
            ApprovalPlan.NodePlan node = plan.getNodes().get(nodeIndex);
            boolean first = nodeIndex == 0;
            boolean sequential = node.getMultiMode() != null
                    && node.getMultiMode() == MultiModeEnum.SEQUENTIAL.getCode();
            for (ApprovalPlan.Approver approver : node.getApprovers()) {
                ApprovalNode entity = new ApprovalNode();
                entity.setApplyId(applyId);
                entity.setRound(round);
                entity.setSeq(node.getSeq());
                entity.setNodeCode(node.getNodeCode());
                entity.setNodeName(node.getNodeName());
                entity.setMultiMode(node.getMultiMode());
                entity.setApproverOrder(approver.getOrder());
                entity.setApproverId(approver.getUserId());
                entity.setApproverName(approver.getNickName());
                entity.setCreatedTime(now);
                if (!first) {
                    entity.setStatus(STATUS_NOT_STARTED);
                } else if (sequential) {
                    entity.setStatus(approver.getOrder() != null && approver.getOrder() == 1
                            ? STATUS_PENDING : STATUS_WAITING);
                } else {
                    entity.setStatus(STATUS_PENDING);
                }
                nodeMapper.insert(entity);
            }
        }
    }

    /**
     * 当前节点仍在处理中：刷新主表当前审批人和最近意见，状态保持审批中。
     *
     * @param apply            申报单
     * @param currentNodeRow   当前节点的一位快照行（提供节点编码名称）
     * @param nextApproverId   新的主表当前审批人（仅兼容展示，待办以快照为准）
     * @param comment          本次审批意见
     */
    private void saveStayOnNode(ProjectApply apply, ApprovalNode currentNodeRow,
                                Long nextApproverId, String comment) {
        ApprovalContext ctx = new ApprovalContext();
        ctx.setNextNode(toFlowNode(currentNodeRow));
        ctx.setNextApproverId(nextApproverId);
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, ApplyEventEnum.APPROVE, ctx);
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                currentNodeRow.getNodeCode(), nextApproverId, comment, null, null, null);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(currentNodeRow.getNodeCode());
        apply.setCurrentApproverId(nextApproverId);
        apply.setVersion(version + 1);
    }

    /**
     * 终审通过：主表置为 APPROVED，清空当前节点并写完成时间，提交后通知申请人并执行终审动作。
     *
     * @param apply   申报单
     * @param comment 审批意见
     */
    private void finishApproved(ProjectApply apply, String comment) {
        ApprovalContext ctx = new ApprovalContext();
        ctx.setNextNode(null);
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, ApplyEventEnum.APPROVE, ctx);
        Date now = new Date();
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                null, null, comment, now, null, null);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(null);
        apply.setCurrentApproverId(null);
        apply.setFinishedTime(now);
        apply.setVersion(version + 1);

        String applyId = apply.getId();
        // 终审通过和投递记录在同一事务内写入，投递记录生成失败则审批一起回滚
        String dispatchId = landingDispatchService.createForApproved(applyId);
        runAfterCommitSafely(() -> {
            // 1. 审批通过通知保持独立，失败不影响审批和投递
            notifyPassSafely(apply);
            // 2. 事务提交后异步投递一次，后续失败由投递 Job 兜底
            if (dispatchId != null) {
                try {
                    landingDispatchService.dispatchAsync(dispatchId);
                } catch (Exception e) {
                    log.error("[审批] 投递任务异步触发失败，等待 Job 兜底。applyId={}，dispatchId={}",
                            applyId, dispatchId, e);
                }
            }
        });
    }

    /**
     * 激活下一节点并推进主表；通知新变为待处理的审批人。
     *
     * @param apply       申报单
     * @param roundRows   本轮全部快照行
     * @param nextNodeRow 下一节点的一行快照
     * @param comment     审批意见
     */
    private void activateNextNodeAndAdvance(ProjectApply apply, List<ApprovalNode> roundRows,
                                            ApprovalNode nextNodeRow, String comment) {
        Integer round = apply.getRound() == null ? 1 : apply.getRound();
        String nextCode = nextNodeRow.getNodeCode();
        List<ApprovalNode> nextRows = rowsOfNode(roundRows, nextCode);
        int nextMode = nextNodeRow.getMultiMode() == null ? MODE_SINGLE : nextNodeRow.getMultiMode();

        List<Long> notifyIds = new ArrayList<>();
        Long nextApproverId;
        if (nextMode == MultiModeEnum.SEQUENTIAL.getCode()) {
            int activated = nodeMapper.activateNodeSequential(apply.getId(), round, nextCode);
            if (activated == 0) {
                throw new ServiceException("操作冲突，请刷新后重试");
            }
            ApprovalNode first = firstByOrder(nextRows);
            if (first == null || first.getApproverId() == null) {
                throw new ServiceException("下一审批节点没有可用审批人，请联系管理员");
            }
            nextApproverId = first.getApproverId();
            notifyIds.add(nextApproverId);
        } else {
            int activated = nodeMapper.activateNodeAll(apply.getId(), round, nextCode);
            if (activated == 0) {
                throw new ServiceException("操作冲突，请刷新后重试");
            }
            ApprovalNode first = firstByOrder(nextRows);
            if (first == null || first.getApproverId() == null) {
                throw new ServiceException("下一审批节点没有可用审批人，请联系管理员");
            }
            // 快照按 userId 升序生成，order 最小的人即 current_approver_id 兼容展示值
            nextApproverId = first.getApproverId();
            for (ApprovalNode row : nextRows) {
                if (row.getApproverId() != null) {
                    notifyIds.add(row.getApproverId());
                }
            }
        }

        ApprovalContext ctx = new ApprovalContext();
        ctx.setNextNode(toFlowNode(nextNodeRow));
        ctx.setNextApproverId(nextApproverId);
        ApplyStatusEnum nextStatus = ApplyStateMachine.fire(apply, ApplyEventEnum.APPROVE, ctx);
        int version = safeVersion(apply);
        int rows = applyMapper.advance(apply.getId(), version, nextStatus.getCode(),
                nextCode, nextApproverId, comment, null, null, null);
        if (rows == 0) {
            throw new ServiceException("操作冲突，请刷新后重试");
        }
        apply.setStatus(nextStatus.getCode());
        apply.setCurrentNode(nextCode);
        apply.setCurrentApproverId(nextApproverId);
        apply.setVersion(version + 1);

        List<Long> finalNotifyIds = new ArrayList<>(notifyIds);
        String nodeName = nextNodeRow.getNodeName();
        runAfterCommitSafely(() -> notifyTodoSafely(apply, finalNotifyIds, nodeName));
    }

    // ==================================================================
    // 行查找与校验辅助
    // ==================================================================

    /**
     * 查本轮某一节点的所有审批人行。
     *
     * @param roundRows 本轮全部行
     * @param nodeCode  节点编码
     * @return 该节点行列表（保持原有 seq/order 排序）
     */
    private List<ApprovalNode> rowsOfNode(List<ApprovalNode> roundRows, String nodeCode) {
        List<ApprovalNode> result = new ArrayList<>();
        if (roundRows == null || nodeCode == null) {
            return result;
        }
        for (ApprovalNode row : roundRows) {
            if (nodeCode.equals(row.getNodeCode())) {
                result.add(row);
            }
        }
        result.sort(Comparator.comparing((ApprovalNode r) -> r.getApproverOrder() == null ? Integer.MAX_VALUE : r.getApproverOrder())
                .thenComparing(r -> r.getApproverId() == null ? Long.MAX_VALUE : r.getApproverId()));
        return result;
    }

    /**
     * 找当前登录人在当前节点的待处理行。
     *
     * @param nodeRows 当前节点行
     * @param userId   当前登录人
     * @return 待处理行，没有返回 null
     */
    private ApprovalNode findPendingMineRow(List<ApprovalNode> nodeRows, Long userId) {
        for (ApprovalNode row : nodeRows) {
            if (Objects.equals(row.getApproverId(), userId)
                    && row.getStatus() != null && row.getStatus() == STATUS_PENDING) {
                return row;
            }
        }
        return null;
    }

    /**
     * 不能操作当前节点时，按本人在快照里的行状态给出具体提示。
     *
     * @param roundRows 本轮全部行
     * @param nodeRows  当前节点行
     * @param userId    当前登录人
     * @return 业务异常
     */
    private ServiceException buildNotAllowedException(List<ApprovalNode> roundRows,
                                                      List<ApprovalNode> nodeRows, Long userId) {
        ApprovalNode mine = null;
        for (ApprovalNode row : nodeRows) {
            if (Objects.equals(row.getApproverId(), userId)) {
                mine = row;
                break;
            }
        }
        if (mine != null && mine.getStatus() != null) {
            int status = mine.getStatus();
            if (status == NodeHandleStatusEnum.WAITING.getCode()) {
                return new ServiceException("还没轮到你审批");
            }
            if (status == NodeHandleStatusEnum.PENDING.getCode()) {
                // 理论上不会走到这里（findPendingMineRow 已经找过），保留兜底
                return new ServiceException("该节点已处理，请刷新后重试");
            }
            if (status == NodeHandleStatusEnum.CANCELED.getCode()) {
                return new ServiceException("该节点已处理或已取消");
            }
            if (status == NodeHandleStatusEnum.PASS.getCode() || status == NodeHandleStatusEnum.REJECT.getCode()) {
                return new ServiceException("该节点已处理");
            }
            if (status == NodeHandleStatusEnum.NOT_STARTED.getCode()) {
                return new ServiceException("当前节点未到");
            }
            return new ServiceException("该节点已处理");
        }
        // 当前节点没有本人行：若本轮后续节点有本人行则说明还没轮到，否则不是当前节点审批人
        if (roundRows != null) {
            for (ApprovalNode row : roundRows) {
                if (Objects.equals(row.getApproverId(), userId)
                        && (Objects.equals(row.getStatus(), NodeHandleStatusEnum.NOT_STARTED.getCode())
                        || Objects.equals(row.getStatus(), NodeHandleStatusEnum.WAITING.getCode()))) {
                    return new ServiceException("当前节点未到");
                }
            }
        }
        return new ServiceException("你不是当前节点的审批人");
    }

    /**
     * 会签是否全部通过。
     *
     * @param nodeRows 当前节点全部行
     * @return 是否全部通过
     */
    private boolean allPassed(List<ApprovalNode> nodeRows) {
        if (nodeRows == null || nodeRows.isEmpty()) {
            return false;
        }
        for (ApprovalNode row : nodeRows) {
            if (row.getStatus() == null || row.getStatus() != STATUS_PASS) {
                return false;
            }
        }
        return true;
    }

    /**
     * 找当前节点第一个待处理行（按节点内顺序）。
     *
     * @param nodeRows 当前节点行
     * @return 待处理行，没有返回 null
     */
    private ApprovalNode findFirstPendingRow(List<ApprovalNode> nodeRows) {
        for (ApprovalNode row : nodeRows) {
            if (row.getStatus() != null && row.getStatus() == STATUS_PENDING) {
                return row;
            }
        }
        return null;
    }

    /**
     * 找依次审批当前审批人之后的下一个等待中行。
     *
     * @param nodeRows    当前节点行
     * @param currentOrder 当前行顺序
     * @return 下一个等待中行，没有返回 null
     */
    private ApprovalNode findNextWaitingRow(List<ApprovalNode> nodeRows, Integer currentOrder) {
        int order = currentOrder == null ? 0 : currentOrder;
        ApprovalNode candidate = null;
        for (ApprovalNode row : nodeRows) {
            if (row.getStatus() != null && row.getStatus() == STATUS_WAITING
                    && row.getApproverOrder() != null && row.getApproverOrder() > order) {
                if (candidate == null || row.getApproverOrder() < candidate.getApproverOrder()) {
                    candidate = row;
                }
            }
        }
        return candidate;
    }

    /**
     * 按节点内顺序取第一个行。
     *
     * @param rows 节点行
     * @return 顺序最小的行，没有返回 null
     */
    private ApprovalNode firstByOrder(List<ApprovalNode> rows) {
        ApprovalNode first = null;
        for (ApprovalNode row : rows) {
            if (first == null || (row.getApproverOrder() != null && first.getApproverOrder() != null
                    && row.getApproverOrder() < first.getApproverOrder())) {
                first = row;
            }
        }
        return first;
    }

    /**
     * 找本轮快照中当前节点之后的下一个节点（按 seq 大于当前 seq 的最小节点）。
     *
     * @param roundRows  本轮全部行
     * @param currentSeq 当前节点 seq
     * @return 下一节点的一行快照，没有返回 null
     */
    private ApprovalNode findNextNodeRow(List<ApprovalNode> roundRows, Integer currentSeq) {
        if (roundRows == null || currentSeq == null) {
            return null;
        }
        ApprovalNode next = null;
        for (ApprovalNode row : roundRows) {
            if (row.getSeq() != null && row.getSeq() > currentSeq) {
                if (next == null || row.getSeq() < next.getSeq()) {
                    next = row;
                }
            }
        }
        return next;
    }

    /**
     * 首节点当前待处理 userId：依次审批取 order=1，其他模式取 userId 最小的人。
     *
     * @param node 首节点计划
     * @return userId
     */
    private Long firstPendingUserId(ApprovalPlan.NodePlan node) {
        List<ApprovalPlan.Approver> approvers = node.getApprovers();
        if (approvers == null || approvers.isEmpty()) {
            throw new ServiceException("首节点没有可用审批人，请检查审批流配置");
        }
        boolean sequential = node.getMultiMode() != null
                && node.getMultiMode() == MultiModeEnum.SEQUENTIAL.getCode();
        if (sequential) {
            for (ApprovalPlan.Approver approver : approvers) {
                if (approver.getOrder() != null && approver.getOrder() == 1) {
                    return approver.getUserId();
                }
            }
        }
        return approvers.get(0).getUserId();
    }

    /**
     * 首节点当前待处理人姓名。
     *
     * @param node 首节点计划
     * @return 姓名
     */
    private String firstPendingUserName(ApprovalPlan.NodePlan node) {
        Long userId = firstPendingUserId(node);
        for (ApprovalPlan.Approver approver : node.getApprovers()) {
            if (Objects.equals(approver.getUserId(), userId)) {
                return approver.getNickName();
            }
        }
        return null;
    }

    /**
     * 首节点需要发待办通知的人员：依次审批只通知 order=1，其他模式通知全部。
     *
     * @param node 首节点计划
     * @return userId 列表
     */
    private List<Long> firstPendingNotifyIds(ApprovalPlan.NodePlan node) {
        List<Long> ids = new ArrayList<>();
        boolean sequential = node.getMultiMode() != null
                && node.getMultiMode() == MultiModeEnum.SEQUENTIAL.getCode();
        for (ApprovalPlan.Approver approver : node.getApprovers()) {
            if (sequential && (approver.getOrder() == null || approver.getOrder() != 1)) {
                continue;
            }
            if (approver.getUserId() != null) {
                ids.add(approver.getUserId());
            }
        }
        return ids;
    }

    /**
     * 审批计划节点转状态机上下文使用的快照节点。
     *
     * @param node 节点计划
     * @return 快照节点
     */
    private ApprovalFlowNode toFlowNode(ApprovalPlan.NodePlan node) {
        ApprovalFlowNode flowNode = new ApprovalFlowNode();
        flowNode.setSeq(node.getSeq());
        flowNode.setNodeCode(node.getNodeCode());
        flowNode.setNodeName(node.getNodeName());
        flowNode.setMultiMode(node.getMultiMode());
        return flowNode;
    }

    /**
     * 审批行转状态机上下文使用的快照节点。
     *
     * @param row 快照行
     * @return 快照节点
     */
    private ApprovalFlowNode toFlowNode(ApprovalNode row) {
        ApprovalFlowNode flowNode = new ApprovalFlowNode();
        flowNode.setSeq(row.getSeq());
        flowNode.setNodeCode(row.getNodeCode());
        flowNode.setNodeName(row.getNodeName());
        flowNode.setMultiMode(row.getMultiMode());
        return flowNode;
    }

    // ==================================================================
    // 通用辅助
    // ==================================================================

    /**
     * 锁定并读取申报单主表行。
     *
     * @param id 申报单 id
     * @return 申报单
     */
    private ProjectApply lockApply(String id) {
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("申报单 id 不能为空");
        }
        ProjectApply apply = applyMapper.selectByIdForUpdate(id);
        if (apply == null) {
            throw new ServiceException("申报单不存在");
        }
        return apply;
    }

    /**
     * 状态机前置校验：当前状态不允许该事件时直接报业务异常。
     *
     * @param apply 申报单
     * @param event 事件
     */
    private void requireEventAllowed(ProjectApply apply, ApplyEventEnum event) {
        if (ApplyStateMachine.canFire(apply.getStatus(), event)) {
            return;
        }
        ApplyStatusEnum from = ApplyStatusEnum.of(apply.getStatus());
        String label = from == null ? apply.getStatus() : from.getLabel();
        throw new ServiceException("当前是【" + label + "】，不能执行【" + event.getLabel() + "】操作");
    }

    /**
     * 取主表当前待审节点编码。
     *
     * @param apply 申报单
     * @return 当前节点编码
     */
    private String requireCurrentNode(ProjectApply apply) {
        String nodeCode = apply.getCurrentNode();
        if (StringUtils.isBlank(nodeCode)) {
            throw new ServiceException("申报单当前节点异常：没有记录待审节点");
        }
        return nodeCode;
    }

    /**
     * 取主表版本号（兼容历史数据未初始化的情况）。
     *
     * @param apply 申报单
     * @return 版本号
     */
    private int safeVersion(ProjectApply apply) {
        return apply.getVersion() == null ? 0 : apply.getVersion();
    }

    /**
     * 当前登录人，未登录直接报业务异常。
     *
     * @return 登录用户
     */
    protected LoginUser currentLoginUser() {
        LoginUser me = com.laigeoffer.pmhub.base.security.utils.SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return me;
    }

    /**
     * 登记事务提交后执行的动作，异常只记录不回滚审批结果。
     *
     * @param action 待执行动作
     */
    private void runAfterCommitSafely(Runnable action) {
        Runnable safeAction = () -> {
            try {
                action.run();
            } catch (Throwable e) {
                log.error("[审批] 事务提交后动作执行失败，审批结果不受影响", e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeAction.run();
                }
            });
        } else {
            safeAction.run();
        }
    }

    /**
     * 逐人发送待办通知，单个失败不影响其他人也不向外抛出。
     *
     * @param apply    申报单
     * @param userIds  接收人
     * @param nodeName 节点名称
     */
    private void notifyTodoSafely(ProjectApply apply, List<Long> userIds, String nodeName) {
        if (userIds == null) {
            return;
        }
        for (Long userId : userIds) {
            try {
                notifyService.notifyTodo(apply, userId, nodeName);
            } catch (Exception e) {
                log.error("[审批通知] 待办通知失败 applyId={}, userId={}", apply.getId(), userId, e);
            }
        }
    }

    /**
     * 发送驳回通知，异常不向外抛出。
     *
     * @param apply   申报单
     * @param comment 驳回原因
     */
    private void notifyRejectSafely(ProjectApply apply, String comment) {
        try {
            notifyService.notifyReject(apply, comment);
        } catch (Exception e) {
            log.error("[审批通知] 驳回通知失败 applyId={}", apply.getId(), e);
        }
    }

    /**
     * 发送通过通知，异常不向外抛出。
     *
     * @param apply 申报单
     */
    private void notifyPassSafely(ProjectApply apply) {
        try {
            notifyService.notifyPass(apply);
        } catch (Exception e) {
            log.error("[审批通知] 通过通知失败 applyId={}", apply.getId(), e);
        }
    }
}