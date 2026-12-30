package com.laigeoffer.pmhub.workflow.apply.resolver;

import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.enums.ApproverTypeEnum;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批人解析测试：指定人员、按角色、排序、单人模式、无人与远程异常。
 */
@ExtendWith(MockitoExtension.class)
class ApproverResolverTest {

    @Mock
    private UserFeignService userFeignService;

    @Mock
    private IApprovalFlowService flowService;

    private ApproverResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new ApproverResolver(userFeignService, flowService);
    }

    private static ApprovalFlowNode specified(int seq, String code, String name, String approverIds, int multiMode) {
        ApprovalFlowNode node = new ApprovalFlowNode();
        node.setSeq(seq);
        node.setNodeCode(code);
        node.setNodeName(name);
        node.setApproverType(ApproverTypeEnum.SPECIFIED.getCode());
        node.setApproverIds(approverIds);
        node.setMultiMode(multiMode);
        return node;
    }

    private static ApprovalFlowNode role(int seq, String code, String name, String roleKey, int multiMode) {
        ApprovalFlowNode node = new ApprovalFlowNode();
        node.setSeq(seq);
        node.setNodeCode(code);
        node.setNodeName(name);
        node.setApproverType(ApproverTypeEnum.ROLE.getCode());
        node.setRoleKey(roleKey);
        node.setMultiMode(multiMode);
        return node;
    }

    private static SysUserVO user(Long userId, String nickName, String... roleKeys) {
        SysUserVO user = new SysUserVO();
        user.setUserId(userId);
        user.setUserName("u" + userId);
        user.setNickName(nickName);
        user.setStatus("0");
        List<SysRole> roles = new ArrayList<>();
        for (String roleKey : roleKeys) {
            SysRole role = new SysRole();
            role.setRoleKey(roleKey);
            roles.add(role);
        }
        user.setRoles(roles);
        return user;
    }

    private void stubUsers(SysUserVO... users) {
        R<List<SysUserVO>> result = R.ok(Arrays.asList(users));
        when(userFeignService.listOfInner(any(SysUserDTO.class), eq(SecurityConstants.INNER))).thenReturn(result);
    }

    @Test
    void resolveSnapshot_roleMultiple_shouldSortByUserIdAndKeepConfiguredMode() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                role(1, "DEPT_REVIEW", "部门审核人", "dept_leader", 2)));
        stubUsers(user(5L, "张伟", "dept_leader"), user(2L, "周雨薇", "dept_leader"),
                user(8L, "张伟二", "other"));

        ApprovalPlan plan = resolver.resolveSnapshot("BUDGET_APPLY");

        ApprovalPlan.NodePlan node = plan.getNodes().get(0);
        assertEquals(2, node.getMultiMode());
        assertEquals(2, node.getApprovers().size());
        assertEquals(2L, node.getApprovers().get(0).getUserId());
        assertEquals(1, node.getApprovers().get(0).getOrder());
        assertEquals("周雨薇", node.getApprovers().get(0).getNickName());
        assertEquals(5L, node.getApprovers().get(1).getUserId());
        assertEquals(2, node.getApprovers().get(1).getOrder());
    }

    @Test
    void resolveSnapshot_roleSingleUser_shouldResolveSingleModeZero() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                role(1, "DEPT_REVIEW", "部门审核人", "dept_leader", 2)));
        stubUsers(user(5L, "张伟", "dept_leader"));

        ApprovalPlan plan = resolver.resolveSnapshot("BUDGET_APPLY");

        assertEquals(0, plan.getNodes().get(0).getMultiMode());
        assertEquals(1, plan.getNodes().get(0).getApprovers().size());
        assertEquals(5L, plan.getNodes().get(0).getApprovers().get(0).getUserId());
    }

    @Test
    void resolveSnapshot_roleShouldIncludeApplicantAndNotFilterDept() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                role(1, "DEPT_REVIEW", "部门审核人", "dept_leader", 3)));
        // 用户 1 是 admin 也带角色，解析时不剔除任何人；不按部门过滤
        stubUsers(user(1L, "管理员", "dept_leader"), user(304L, "赵磊", "dept_leader"));

        ApprovalPlan plan = resolver.resolveSnapshot("BUDGET_APPLY");

        assertEquals(2, plan.getNodes().get(0).getApprovers().size());
        assertEquals(1L, plan.getNodes().get(0).getApprovers().get(0).getUserId());
        assertEquals(304L, plan.getNodes().get(0).getApprovers().get(1).getUserId());
        assertEquals(3, plan.getNodes().get(0).getMultiMode());
    }

    @Test
    void resolveSnapshot_roleWithoutUsers_shouldThrowNoApprover() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                role(1, "DEPT_REVIEW", "部门审核人", "dept_leader", 1)));
        stubUsers(user(8L, "张伟二", "other"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> resolver.resolveSnapshot("BUDGET_APPLY"));
        assertEquals("第 1 级【部门审核人】没有可用审批人", ex.getMessage());
    }

    @Test
    void resolveSnapshot_specifiedMultiple_shouldDedupSortAndKeepConfiguredMode() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                specified(2, "FINANCE_REVIEW", "财务审核", "8, 1000,8", 1)));
        stubUsers(user(1000L, "陈静"), user(8L, "张伟"));

        ApprovalPlan plan = resolver.resolveSnapshot("BUDGET_APPLY");

        ApprovalPlan.NodePlan node = plan.getNodes().get(0);
        assertEquals(1, node.getMultiMode());
        assertEquals(2, node.getApprovers().size());
        assertEquals(8L, node.getApprovers().get(0).getUserId());
        assertEquals("张伟", node.getApprovers().get(0).getNickName());
        assertEquals(1, node.getApprovers().get(0).getOrder());
        assertEquals(1000L, node.getApprovers().get(1).getUserId());
        assertEquals(2, node.getApprovers().get(1).getOrder());
    }

    @Test
    void resolveSnapshot_specifiedSingle_shouldResolveSingleModeZero() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                specified(1, "ONE", "单人节点", "5", 3)));
        stubUsers(user(5L, "孙可"));

        ApprovalPlan plan = resolver.resolveSnapshot("BUDGET_APPLY");

        assertEquals(0, plan.getNodes().get(0).getMultiMode());
        assertEquals(5L, plan.getNodes().get(0).getApprovers().get(0).getUserId());
    }

    @Test
    void resolveSnapshot_specifiedMissingOrDisabled_shouldThrow() {
        when(flowService.activeNodes("BUDGET_APPLY")).thenReturn(Collections.singletonList(
                specified(1, "FINANCE_REVIEW", "财务审核", "8,999", 1)));
        stubUsers(user(8L, "张伟"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> resolver.resolveSnapshot("BUDGET_APPLY"));
        assertEquals("第 1 级【财务审核】指定人员不存在或已停用：999", ex.getMessage());
    }

    @Test
    void resolveSnapshot_blankFlowKey_shouldUseProjectApply() {
        when(flowService.activeNodes(IApprovalFlowService.FLOW_PROJECT_APPLY)).thenReturn(Collections.singletonList(
                specified(1, "ONE", "单人节点", "5", 1)));
        stubUsers(user(5L, "孙可"));

        resolver.resolveSnapshot(null);

        verify(flowService).activeNodes(IApprovalFlowService.FLOW_PROJECT_APPLY);
    }

    @Test
    void resolveSnapshot_userServiceUnavailable_shouldThrow() {
        when(flowService.activeNodes("PROJECT_APPLY")).thenReturn(Collections.singletonList(
                specified(1, "ONE", "单人节点", "5", 1)));
        when(userFeignService.listOfInner(any(SysUserDTO.class), eq(SecurityConstants.INNER)))
                .thenThrow(new RuntimeException("timeout"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> resolver.resolveSnapshot("PROJECT_APPLY"));
        assertEquals("获取审批人失败：用户服务暂时不可用，请稍后重试", ex.getMessage());
    }
}