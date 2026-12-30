package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApproveDTO;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.MultiModeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.landing.service.IApplyLandingDispatchService;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApprovalPlan;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApproverResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批引擎测试：覆盖快照提交、单人/会签/或签/依次推进、驳回、撤回、非法操作与依赖异常。
 * <p>
 * Mapper 全部使用 Mock，不依赖数据库；事务提交后的通知/终审动作在无事务环境下会立即执行，
 * 用来验证异常被吞掉且不影响已完成的审批结果。
 */
@ExtendWith(MockitoExtension.class)
class ApplyApprovalServiceTest {

    @Mock
    private ProjectApplyMapper applyMapper;

    @Mock
    private ApprovalNodeMapper nodeMapper;

    @Mock
    private ApproverResolver approverResolver;

    @Mock
    private IApprovalNotifyService notifyService;

    @Mock
    private IApplyLandingDispatchService landingDispatchService;

    @Mock
    private ApplyFormService applyFormService;

    private TestableService service;

    private LoginUser currentUser;

    /**
     * 绕过静态安全上下文，直接注入当前登录人。
     */
    private static class TestableService extends ApplyApprovalService {
        private LoginUser loginUser;

        TestableService(ProjectApplyMapper applyMapper, ApprovalNodeMapper nodeMapper,
                        ApproverResolver approverResolver, IApprovalNotifyService notifyService,
                        IApplyLandingDispatchService landingDispatchService, ApplyFormService applyFormService) {
            super(applyMapper, nodeMapper, approverResolver, notifyService, landingDispatchService, applyFormService);
        }

        void setLoginUser(LoginUser loginUser) {
            this.loginUser = loginUser;
        }

        @Override
        protected LoginUser currentLoginUser() {
            return loginUser;
        }
    }

    @BeforeEach
    void setUp() {
        service = new TestableService(applyMapper, nodeMapper, approverResolver, notifyService,
                landingDispatchService, applyFormService);
        currentUser = loginUser(1L, "申请人");
        service.setLoginUser(currentUser);
    }

    private static LoginUser loginUser(Long id, String name) {
        LoginUser user = new LoginUser();
        user.setUserId(id);
        user.setNickName(name);
        return user;
    }

    private static ProjectApply apply(String status, int round) {
        ProjectApply apply = new ProjectApply();
        apply.setId("a1");
        apply.setApplyNo("SB202612230001");
        apply.setProjectName("测试项目");
        apply.setTypeCode("PROJECT_APPLY");
        apply.setLeaderId(1L);
        apply.setLeaderName("申请人");
        apply.setStatus(status);
        apply.setRound(round);
        apply.setVersion(0);
        apply.setCurrentNode("APPROVED".equals(status) ? null : "N1");
        return apply;
    }

    private static ApprovalNode row(String id, int seq, String nodeCode, int multiMode, int order,
                                    Long approverId, int status) {
        ApprovalNode row = new ApprovalNode();
        row.setId(id);
        row.setApplyId("a1");
        row.setRound(1);
        row.setSeq(seq);
        row.setNodeCode(nodeCode);
        row.setNodeName("节点" + seq);
        row.setMultiMode(multiMode);
        row.setApproverOrder(order);
        row.setApproverId(approverId);
        row.setApproverName("用户" + approverId);
        row.setStatus(status);
        return row;
    }

    private static ApprovalPlan.NodePlan planNode(int seq, String code, int multiMode, Long... userIds) {
        ApprovalPlan.NodePlan node = new ApprovalPlan.NodePlan();
        node.setSeq(seq);
        node.setNodeCode(code);
        node.setNodeName("节点" + seq);
        node.setMultiMode(multiMode);
        List<ApprovalPlan.Approver> approvers = new ArrayList<>();
        int order = 1;
        for (Long userId : userIds) {
            ApprovalPlan.Approver approver = new ApprovalPlan.Approver();
            approver.setUserId(userId);
            approver.setNickName("用户" + userId);
            approver.setOrder(order++);
            approvers.add(approver);
        }
        node.setApprovers(approvers);
        return node;
    }

    private static ApprovalPlan plan(ApprovalPlan.NodePlan... nodes) {
        ApprovalPlan plan = new ApprovalPlan();
        plan.setNodes(new ArrayList<>(Arrays.asList(nodes)));
        return plan;
    }

    private static ApproveDTO comment(String text) {
        ApproveDTO dto = new ApproveDTO();
        dto.setComment(text);
        return dto;
    }

    // ==================================================================
    // 提交
    // ==================================================================

    @Test
    void submit_draft_singleNode_shouldCreateSnapshotAndAdvanceToPending() {
        ProjectApply apply = apply(ApplyStatusEnum.DRAFT.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(approverResolver.resolveSnapshot("PROJECT_APPLY"))
                .thenReturn(plan(planNode(1, "N1", 0, 5L)));
        when(nodeMapper.selectCount(any())).thenReturn(0L);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), anyString(), anyLong(),
                any(), any(), any(), any())).thenReturn(1);

        service.submit("a1", new ApplySubmitDTO());

        ArgumentCaptor<ApprovalNode> captor = ArgumentCaptor.forClass(ApprovalNode.class);
        verify(nodeMapper).insert(captor.capture());
        ApprovalNode inserted = captor.getValue();
        assertEquals("a1", inserted.getApplyId());
        assertEquals(1, inserted.getRound());
        assertEquals(1, inserted.getSeq());
        assertEquals("N1", inserted.getNodeCode());
        assertEquals(0, inserted.getMultiMode());
        assertEquals(1, inserted.getApproverOrder());
        assertEquals(5L, inserted.getApproverId());
        assertEquals(NodeHandleStatusEnum.PENDING.getCode(), inserted.getStatus());
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(5L),
                isNull(), isNull(), eq(1), any(Date.class));
        verify(notifyService).notifyTodo(apply, 5L, "节点1");
    }

    @Test
    void submit_rejectedResubmit_shouldIncrementRoundAndInitSequentialStatuses() {
        ProjectApply apply = apply(ApplyStatusEnum.REJECTED.getCode(), 1);
        apply.setSubmittedTime(new Date());
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        // 首节点依次审批 2 人；第二节点会签 2 人
        when(approverResolver.resolveSnapshot("PROJECT_APPLY")).thenReturn(plan(
                planNode(1, "N1", 3, 2L, 3L),
                planNode(2, "N2", 1, 8L, 9L)));
        when(nodeMapper.selectCount(any())).thenReturn(3L);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), anyString(), anyLong(),
                any(), any(), any(), any())).thenReturn(1);

        service.submit("a1", new ApplySubmitDTO());

        ArgumentCaptor<ApprovalNode> captor = ArgumentCaptor.forClass(ApprovalNode.class);
        verify(nodeMapper, times(4)).insert(captor.capture());
        List<ApprovalNode> rows = captor.getAllValues();
        // 首节点依次审批：order1 待处理，order2 等待中
        assertEquals(2, rows.get(0).getRound());
        assertEquals(3, rows.get(0).getMultiMode());
        assertEquals(1, rows.get(0).getApproverOrder());
        assertEquals(2L, rows.get(0).getApproverId());
        assertEquals(NodeHandleStatusEnum.PENDING.getCode(), rows.get(0).getStatus());
        assertEquals(2, rows.get(1).getApproverOrder());
        assertEquals(NodeHandleStatusEnum.WAITING.getCode(), rows.get(1).getStatus());
        // 后续节点：全部未开始
        assertEquals(NodeHandleStatusEnum.NOT_STARTED.getCode(), rows.get(2).getStatus());
        assertEquals(NodeHandleStatusEnum.NOT_STARTED.getCode(), rows.get(3).getStatus());
        // 重提轮次 +1，保留首次提交时间（advance 的 submittedTime 传 null 表示不改）
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(2L),
                isNull(), isNull(), eq(2), isNull());
        // 依次审批只通知 order=1
        verify(notifyService).notifyTodo(apply, 2L, "节点1");
        verify(notifyService, never()).notifyTodo(apply, 3L, "节点1");
    }

    @Test
    void submit_afterWithdrawDraft_shouldIncreaseRound() {
        ProjectApply apply = apply(ApplyStatusEnum.DRAFT.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(approverResolver.resolveSnapshot("PROJECT_APPLY"))
                .thenReturn(plan(planNode(1, "N1", 0, 5L)));
        // 撤回后仍是草稿，但该单已有快照行，重提必须进入下一轮
        when(nodeMapper.selectCount(any())).thenReturn(1L);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), anyString(), anyLong(),
                any(), any(), any(), any())).thenReturn(1);

        service.submit("a1", new ApplySubmitDTO());

        ArgumentCaptor<ApprovalNode> captor = ArgumentCaptor.forClass(ApprovalNode.class);
        verify(nodeMapper).insert(captor.capture());
        assertEquals(2, captor.getValue().getRound());
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(5L),
                isNull(), isNull(), eq(2), any(Date.class));
    }

    @Test
    void submit_notApplicant_shouldReject() {
        ProjectApply apply = apply(ApplyStatusEnum.DRAFT.getCode(), 1);
        apply.setLeaderId(99L);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.submit("a1", new ApplySubmitDTO()));
        assertEquals("只能提交自己的申报", ex.getMessage());
        verify(approverResolver, never()).resolveSnapshot(anyString());
    }

    @Test
    void submit_whenPending_shouldRejectDuplicateSubmit() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.submit("a1", new ApplySubmitDTO()));
        assertEquals("当前是【审批中】，不能重复提交", ex.getMessage());
        verify(nodeMapper, never()).insert(any(ApprovalNode.class));
    }

    // ==================================================================
    // 通过：单人 / 会签 / 或签 / 依次
    // ==================================================================

    @Test
    void approve_singleNode_shouldFinishApprovedAndCreateDispatch() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 1L, 0)));
        when(nodeMapper.passIfPending("r1", 1L, "同意")).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);
        when(landingDispatchService.createForApproved("a1")).thenReturn("d1");

        service.approve("a1", comment("同意"));

        verify(applyMapper).advance(eq("a1"), eq(0), eq("APPROVED"), isNull(), isNull(),
                eq("同意"), any(Date.class), isNull(), isNull());
        verify(notifyService).notifyPass(apply);
        verify(landingDispatchService).createForApproved("a1");
        verify(landingDispatchService).dispatchAsync("d1");
    }

    @Test
    void approve_lastNodePassed_shouldActivateNextNodeAllAndNotifyAll() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        List<ApprovalNode> rows = Arrays.asList(
                row("r1", 1, "N1", 0, 1, 1L, 0),
                row("r2", 2, "N2", 1, 1, 8L, 6),
                row("r3", 2, "N2", 1, 2, 9L, 6));
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(rows);
        when(nodeMapper.passIfPending("r1", 1L, null)).thenReturn(1);
        when(nodeMapper.activateNodeAll("a1", 1, "N2")).thenReturn(2);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", null);

        verify(nodeMapper).activateNodeAll("a1", 1, "N2");
        verify(nodeMapper, never()).activateNodeSequential(anyString(), anyInt(), anyString());
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N2"), eq(8L),
                isNull(), isNull(), isNull(), isNull());
        verify(notifyService).notifyTodo(apply, 8L, "节点2");
        verify(notifyService).notifyTodo(apply, 9L, "节点2");
    }

    @Test
    void approve_countersign_notAllPassed_shouldStayOnNodeAndUpdateCurrentApprover() {
        currentUser = loginUser(8L, "用户8");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        ApprovalNode mine = row("r1", 1, "N1", 1, 1, 8L, 0);
        ApprovalNode other = row("r2", 1, "N1", 1, 2, 9L, 0);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(mine, other));
        when(nodeMapper.passIfPending("r1", 8L, "同意")).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", comment("同意"));

        verify(nodeMapper, never()).activateNodeAll(anyString(), anyInt(), anyString());
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(9L),
                eq("同意"), isNull(), isNull(), isNull());
        verify(notifyService, never()).notifyTodo(any(), any(), any());
        verify(notifyService, never()).notifyPass(any());
    }

    @Test
    void approve_countersign_allPassed_shouldAdvanceToNextNode() {
        currentUser = loginUser(9L, "用户9");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        ApprovalNode passed = row("r1", 1, "N1", 1, 1, 8L, 1);
        ApprovalNode mine = row("r2", 1, "N1", 1, 2, 9L, 0);
        ApprovalNode next = row("r3", 2, "N2", 0, 1, 10L, 6);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(passed, mine, next));
        when(nodeMapper.passIfPending("r2", 9L, null)).thenReturn(1);
        when(nodeMapper.activateNodeAll("a1", 1, "N2")).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", null);

        verify(nodeMapper).activateNodeAll("a1", 1, "N2");
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N2"), eq(10L),
                isNull(), isNull(), isNull(), isNull());
        verify(notifyService).notifyTodo(apply, 10L, "节点2");
    }

    @Test
    void approve_orsign_shouldCancelOtherPendingAndFinishWhenLastNode() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        ApprovalNode mine = row("r1", 1, "N1", 2, 1, 1L, 0);
        ApprovalNode other = row("r2", 1, "N1", 2, 2, 2L, 0);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(mine, other));
        when(nodeMapper.passIfPending("r1", 1L, "同意")).thenReturn(1);
        when(nodeMapper.cancelOtherPending("a1", 1, "N1", "r1")).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", comment("同意"));

        verify(nodeMapper).cancelOtherPending("a1", 1, "N1", "r1");
        verify(applyMapper).advance(eq("a1"), eq(0), eq("APPROVED"), isNull(), isNull(),
                eq("同意"), any(Date.class), isNull(), isNull());
        verify(notifyService).notifyPass(apply);
    }

    @Test
    void approve_sequential_shouldActivateNextWaitingOnlyAndNotifyNext() {
        currentUser = loginUser(2L, "用户2");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        ApprovalNode mine = row("r1", 1, "N1", 3, 1, 2L, 0);
        ApprovalNode waiting2 = row("r2", 1, "N1", 3, 2, 3L, 5);
        ApprovalNode waiting3 = row("r3", 1, "N1", 3, 3, 4L, 5);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(mine, waiting2, waiting3));
        when(nodeMapper.passIfPending("r1", 2L, "同意")).thenReturn(1);
        when(nodeMapper.activateWaiting("r2")).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", comment("同意"));

        verify(nodeMapper).activateWaiting("r2");
        verify(nodeMapper, never()).activateWaiting("r3");
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(3L),
                eq("同意"), isNull(), isNull(), isNull());
        verify(notifyService).notifyTodo(apply, 3L, "节点1");
        verify(notifyService, never()).notifyTodo(apply, 4L, "节点1");
    }

    @Test
    void approve_sequential_lastPerson_shouldPassNodeAndFinish() {
        currentUser = loginUser(3L, "用户3");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        ApprovalNode passed = row("r1", 1, "N1", 3, 1, 2L, 1);
        ApprovalNode mine = row("r2", 1, "N1", 3, 2, 3L, 0);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(passed, mine));
        when(nodeMapper.passIfPending("r2", 3L, null)).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", null);

        verify(nodeMapper, never()).activateWaiting(anyString());
        verify(applyMapper).advance(eq("a1"), eq(0), eq("APPROVED"), isNull(), isNull(),
                isNull(), any(Date.class), isNull(), isNull());
    }

    @Test
    void approve_sequentialNodeActivation_shouldOnlyActivateOrderOne() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        List<ApprovalNode> rows = Arrays.asList(
                row("r1", 1, "N1", 0, 1, 1L, 0),
                row("r2", 2, "N2", 3, 1, 5L, 6),
                row("r3", 2, "N2", 3, 2, 6L, 6));
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(rows);
        when(nodeMapper.passIfPending("r1", 1L, null)).thenReturn(1);
        when(nodeMapper.activateNodeSequential("a1", 1, "N2")).thenReturn(2);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.approve("a1", null);

        verify(nodeMapper).activateNodeSequential("a1", 1, "N2");
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N2"), eq(5L),
                isNull(), isNull(), isNull(), isNull());
        verify(notifyService).notifyTodo(apply, 5L, "节点2");
        verify(notifyService, never()).notifyTodo(apply, 6L, "节点2");
    }

    // ==================================================================
    // 通过：异常与边界
    // ==================================================================

    @Test
    void approve_waitingUserEarly_shouldBeRejected() {
        currentUser = loginUser(3L, "用户3");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(
                row("r1", 1, "N1", 3, 1, 2L, 0),
                row("r2", 1, "N1", 3, 2, 3L, 5)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("还没轮到你审批", ex.getMessage());
        verify(nodeMapper, never()).passIfPending(anyString(), anyLong(), any());
    }

    @Test
    void approve_laterNodeUserEarly_shouldBeRejected() {
        currentUser = loginUser(8L, "用户8");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(
                row("r1", 1, "N1", 0, 1, 2L, 0),
                row("r2", 2, "N2", 0, 1, 8L, 6)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("当前节点未到", ex.getMessage());
        verify(nodeMapper, never()).passIfPending(anyString(), anyLong(), any());
    }

    @Test
    void approve_notCurrentApprover_shouldBeRejected() {
        currentUser = loginUser(99L, "路人");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 2L, 0)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("你不是当前节点的审批人", ex.getMessage());
    }

    @Test
    void approve_repeatAfterPassed_shouldBeRejected() {
        currentUser = loginUser(2L, "用户2");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(Arrays.asList(
                row("r1", 1, "N1", 1, 1, 2L, 1),
                row("r2", 1, "N1", 1, 2, 3L, 0)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("该节点已处理", ex.getMessage());
    }

    @Test
    void approve_conditionUpdateAffectsZeroRows_shouldThrowConflict() {
        currentUser = loginUser(2L, "用户2");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 2L, 0)));
        when(nodeMapper.passIfPending("r1", 2L, null)).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("该节点已处理，请刷新后重试", ex.getMessage());
        verify(applyMapper, never()).advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any());
    }

    @Test
    void approve_whenAlreadyApproved_shouldBeRejectedByStateMachine() {
        ProjectApply apply = apply(ApplyStatusEnum.APPROVED.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("当前是【已通过】，不能执行【通过】操作", ex.getMessage());
        verify(nodeMapper, never()).selectRoundRowsForUpdate(anyString(), anyInt());
    }

    // ==================================================================
    // 驳回
    // ==================================================================

    @Test
    void reject_anyApprover_shouldRejectWholeApplyAndCancelRound() {
        currentUser = loginUser(8L, "用户8");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        List<ApprovalNode> rows = Arrays.asList(
                row("r1", 1, "N1", 1, 1, 8L, 0),
                row("r2", 1, "N1", 1, 2, 9L, 5),
                row("r3", 2, "N2", 0, 1, 10L, 6));
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1)).thenReturn(rows);
        when(nodeMapper.rejectIfPending("r1", 8L, "材料不全")).thenReturn(1);
        when(nodeMapper.cancelRoundPending("a1", 1)).thenReturn(2);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.reject("a1", comment("材料不全"));

        verify(nodeMapper).rejectIfPending("r1", 8L, "材料不全");
        verify(nodeMapper).cancelRoundPending("a1", 1);
        verify(applyMapper).advance(eq("a1"), eq(0), eq("REJECTED"), isNull(), isNull(),
                eq("材料不全"), any(Date.class), isNull(), isNull());
        verify(notifyService).notifyReject(apply, "材料不全");
        verify(landingDispatchService, never()).createForApproved(anyString());
    }

    @Test
    void reject_withoutReason_shouldBeRejectedBeforeLock() {
        ServiceException ex = assertThrows(ServiceException.class, () -> service.reject("a1", comment("  ")));
        assertEquals("请填写驳回原因", ex.getMessage());
        verify(applyMapper, never()).selectByIdForUpdate(anyString());
    }

    @Test
    void reject_afterRoundRejected_shouldBeRejectedByStateMachine() {
        ProjectApply apply = apply(ApplyStatusEnum.REJECTED.getCode(), 1);
        apply.setCurrentNode(null);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.reject("a1", comment("驳回")));
        assertEquals("当前是【已驳回】，不能执行【驳回】操作", ex.getMessage());
    }

    @Test
    void reject_oldRoundApprover_shouldNotRejectCurrentRound() {
        currentUser = loginUser(7L, "用户7");
        service.setLoginUser(currentUser);
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 2);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        // 当前轮（round=2）只有用户2，旧轮次用户7已不在当前轮快照中
        ApprovalNode current = row("r1", 1, "N1", 0, 1, 2L, 0);
        current.setRound(2);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 2)).thenReturn(Collections.singletonList(current));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.reject("a1", comment("驳回")));
        assertEquals("你不是当前节点的审批人", ex.getMessage());
        verify(nodeMapper, never()).rejectIfPending(anyString(), anyLong(), any());
    }

    // ==================================================================
    // 撤回
    // ==================================================================

    @Test
    void withdraw_pendingApplicant_shouldCancelRoundAndReturnToDraft() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);

        service.withdraw("a1");

        verify(nodeMapper).cancelRoundPending("a1", 1);
        verify(applyMapper).advance(eq("a1"), eq(0), eq("DRAFT"), isNull(), isNull(),
                eq("申请人已撤回"), isNull(), isNull(), isNull());
    }

    @Test
    void withdraw_notApplicant_shouldBeRejected() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setLeaderId(99L);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.withdraw("a1"));
        assertEquals("只能撤回自己的申报", ex.getMessage());
        verify(nodeMapper, never()).cancelRoundPending(anyString(), anyInt());
    }

    @Test
    void withdraw_whenDraft_shouldBeRejectedByStateMachine() {
        ProjectApply apply = apply(ApplyStatusEnum.DRAFT.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.withdraw("a1"));
        assertEquals("当前是【草稿】，不能执行【撤回】操作", ex.getMessage());
    }

    // ==================================================================
    // 依赖异常
    // ==================================================================

    @Test
    void approve_notifyFailure_shouldNotRevertApprovalOrSkipDispatch() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 1L, 0)));
        when(nodeMapper.passIfPending("r1", 1L, null)).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);
        when(landingDispatchService.createForApproved("a1")).thenReturn("d1");
        doThrow(new RuntimeException("消息服务异常")).when(notifyService).notifyPass(any());

        service.approve("a1", null);

        verify(applyMapper).advance(eq("a1"), eq(0), eq("APPROVED"), isNull(), isNull(),
                isNull(), any(Date.class), isNull(), isNull());
        verify(landingDispatchService).createForApproved("a1");
        verify(landingDispatchService).dispatchAsync("d1");
    }

    @Test
    void approve_dispatchAsyncFailure_shouldNotRevertApprovalOrThrow() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 1L, 0)));
        when(nodeMapper.passIfPending("r1", 1L, null)).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(1);
        when(landingDispatchService.createForApproved("a1")).thenReturn("d1");
        doThrow(new RuntimeException("线程池异常")).when(landingDispatchService).dispatchAsync("d1");

        service.approve("a1", null);

        verify(notifyService).notifyPass(apply);
        verify(landingDispatchService).dispatchAsync("d1");
        verify(applyMapper).advance(eq("a1"), eq(0), eq("APPROVED"), isNull(), isNull(),
                isNull(), any(Date.class), isNull(), isNull());
    }

    @Test
    void submit_notifyFailure_shouldNotRevertSubmit() {
        ProjectApply apply = apply(ApplyStatusEnum.DRAFT.getCode(), 1);
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(approverResolver.resolveSnapshot("PROJECT_APPLY"))
                .thenReturn(plan(planNode(1, "N1", 0, 5L)));
        when(nodeMapper.selectCount(any())).thenReturn(0L);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), anyString(), anyLong(),
                any(), any(), any(), any())).thenReturn(1);
        doThrow(new RuntimeException("通知异常")).when(notifyService).notifyTodo(any(), anyLong(), anyString());

        service.submit("a1", new ApplySubmitDTO());

        verify(nodeMapper).insert(any(ApprovalNode.class));
        verify(applyMapper).advance(eq("a1"), eq(0), eq("PENDING"), eq("N1"), eq(5L),
                isNull(), isNull(), eq(1), any(Date.class));
    }

    @Test
    void approve_advanceConflict_shouldThrowConflict() {
        ProjectApply apply = apply(ApplyStatusEnum.PENDING.getCode(), 1);
        apply.setCurrentNode("N1");
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply);
        when(nodeMapper.selectRoundRowsForUpdate("a1", 1))
                .thenReturn(Collections.singletonList(row("r1", 1, "N1", 0, 1, 1L, 0)));
        when(nodeMapper.passIfPending("r1", 1L, null)).thenReturn(1);
        when(applyMapper.advance(anyString(), anyInt(), anyString(), any(), any(),
                any(), any(), any(), any())).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.approve("a1", null));
        assertEquals("操作冲突，请刷新后重试", ex.getMessage());
    }
}
