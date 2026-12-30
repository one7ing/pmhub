package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDept;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlow;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowNodeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalFlowVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalUserOptionVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.FlowNodeConfigVO;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalFlowMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalFlowNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 流程节点配置读写测试。
 */
@ExtendWith(MockitoExtension.class)
class ApprovalFlowServiceImplNodeTest {

    @Mock
    private ApprovalFlowMapper flowMapper;

    @Mock
    private ApprovalFlowNodeMapper nodeMapper;

    @Mock
    private ProjectApplyMapper applyMapper;

    @Mock
    private UserFeignService userFeignService;

    private TestableService service;

    private final LoginUser admin = adminUser();

    /**
     * 绕过静态安全上下文，直接注入管理员。
     */
    private static class TestableService extends ApprovalFlowServiceImpl {
        private final LoginUser loginUser;

        TestableService(ApprovalFlowMapper flowMapper, ApprovalFlowNodeMapper nodeMapper,
                        ProjectApplyMapper applyMapper, FormSchemaCodec codec,
                        FormSchemaValidator validator, UserFeignService userFeignService,
                        LoginUser loginUser) {
            super(flowMapper, nodeMapper, applyMapper, codec, validator, userFeignService);
            this.loginUser = loginUser;
        }

        @Override
        protected LoginUser requireAdmin() {
            return loginUser;
        }
    }

    private static LoginUser adminUser() {
        SysUser sysUser = new SysUser();
        sysUser.setUserId(1L);
        sysUser.setUserName("admin");
        sysUser.setNickName("管理员");
        LoginUser user = new LoginUser();
        user.setUserId(1L);
        user.setUser(sysUser);
        return user;
    }

    private static ApprovalFlow flow() {
        ApprovalFlow flow = new ApprovalFlow();
        flow.setId(10L);
        flow.setFlowKey("BUDGET_APPLY");
        flow.setFlowName("预算申报");
        flow.setStatus(0);
        return flow;
    }

    private static SysUserVO user(Long id, String userName, String nickName, String deptName, String... roleKeys) {
        SysUserVO user = new SysUserVO();
        user.setUserId(id);
        user.setUserName(userName);
        user.setNickName(nickName);
        user.setStatus("0");
        SysDept dept = new SysDept();
        dept.setDeptName(deptName);
        user.setDept(dept);
        List<SysRole> roles = new ArrayList<>();
        for (String roleKey : roleKeys) {
            SysRole role = new SysRole();
            role.setRoleKey(roleKey);
            role.setRoleName(roleKey + "角色");
            roles.add(role);
        }
        user.setRoles(roles);
        return user;
    }

    private void stubUsers() {
        when(userFeignService.listOfInner(any(SysUserDTO.class), anyString()))
                .thenReturn(R.ok(Arrays.asList(
                        user(2L, "zhouyuwei", "周雨薇", "研发部", "dept_leader"),
                        user(3L, "lisiyuan", "李思远", "测试部", "dept_leader", "finance"),
                        user(5L, "sunke", "孙可", "管理部", "management")
                )));
    }

    private FlowNodeSaveDTO node(String code, String name, int approverType) {
        FlowNodeSaveDTO dto = new FlowNodeSaveDTO();
        dto.setNodeCode(code);
        dto.setNodeName(name);
        dto.setApproverType(approverType);
        dto.setEnabled(0);
        return dto;
    }

    @BeforeEach
    void setUp() {
        service = new TestableService(flowMapper, nodeMapper, applyMapper,
                new FormSchemaCodec(new ObjectMapper()), new FormSchemaValidator(),
                userFeignService, admin);
    }

    @Test
    void saveNodes_multiSpecifiedAndRole_shouldSortIdsAndRewriteInOrder() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO dept = node("DEPT_REVIEW", "部门审核", 2);
        dept.setRoleKey("dept_leader");
        dept.setMultiMode(2);
        FlowNodeSaveDTO finance = node("FINANCE_REVIEW", "财务审核", 1);
        finance.setApproverIds(Arrays.asList(3L, 2L, 3L));
        finance.setMultiMode(1);
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Arrays.asList(dept, finance));

        service.saveNodes(save);

        ArgumentCaptor<ApprovalFlowNode> captor = ArgumentCaptor.forClass(ApprovalFlowNode.class);
        verify(nodeMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        List<ApprovalFlowNode> inserted = captor.getAllValues();
        assertEquals(1, inserted.get(0).getSeq());
        assertEquals(10L, inserted.get(0).getFlowId());
        assertEquals("dept_leader", inserted.get(0).getRoleKey());
        assertNull(inserted.get(0).getApproverIds());
        assertEquals(2, inserted.get(0).getMultiMode());
        assertEquals(2, inserted.get(1).getSeq());
        assertEquals("2,3", inserted.get(1).getApproverIds());
        assertEquals(1, inserted.get(1).getMultiMode());
        assertNull(inserted.get(1).getRoleKey());
        verify(flowMapper).updateById(any(ApprovalFlow.class));
    }

    @Test
    void saveNodes_singleSpecified_shouldIgnoreMultiModeAndStoreDefaultOne() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO only = node("ONLY_REVIEW", "单人审核", 1);
        only.setApproverIds(Collections.singletonList(5L));
        only.setMultiMode(3);
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(only));

        service.saveNodes(save);

        ArgumentCaptor<ApprovalFlowNode> captor = ArgumentCaptor.forClass(ApprovalFlowNode.class);
        verify(nodeMapper).insert(captor.capture());
        assertEquals("5", captor.getValue().getApproverIds());
        assertEquals(1, captor.getValue().getMultiMode());
    }

    @Test
    void saveNodes_roleWithoutMultiMode_shouldDefaultCountersign() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO role = node("ROLE_REVIEW", "角色审核", 2);
        role.setRoleKey("dept_leader");
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(role));

        service.saveNodes(save);

        ArgumentCaptor<ApprovalFlowNode> captor = ArgumentCaptor.forClass(ApprovalFlowNode.class);
        verify(nodeMapper).insert(captor.capture());
        assertEquals(1, captor.getValue().getMultiMode());
        assertEquals("dept_leader", captor.getValue().getRoleKey());
    }

    @Test
    void saveNodes_multiSpecifiedWithoutMultiMode_shouldRejectAndNotWrite() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("FINANCE_REVIEW", "财务审核", 1);
        node.setApproverIds(Arrays.asList(2L, 3L));
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("多个审批人"));
        verify(flowMapper, never()).updateById(any(ApprovalFlow.class));
        verify(nodeMapper, never()).insert(any(ApprovalFlowNode.class));
        verify(nodeMapper, never()).delete(any());
    }

    @Test
    void saveNodes_specifiedEmpty_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("EMPTY_REVIEW", "空人员", 1);
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("必须选择指定人员"));
    }

    @Test
    void saveNodes_unknownUser_shouldRejectWithUserId() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("FINANCE_REVIEW", "财务审核", 1);
        node.setApproverIds(Collections.singletonList(999L));
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("指定人员不存在：999"));
    }

    @Test
    void saveNodes_roleMissingKey_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("ROLE_REVIEW", "角色审核", 2);
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("必须选择审批角色"));
    }

    @Test
    void saveNodes_invalidRoleKey_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("ROLE_REVIEW", "角色审核", 2);
        node.setRoleKey("bad role!");
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("审批角色标识不合法"));
    }

    @Test
    void saveNodes_duplicateNodeCode_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO first = node("DEPT_REVIEW", "部门审核", 2);
        first.setRoleKey("dept_leader");
        FlowNodeSaveDTO second = node("DEPT_REVIEW", "部门复核", 2);
        second.setRoleKey("finance");
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Arrays.asList(first, second));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("节点编码重复"));
    }

    @Test
    void saveNodes_noEnabledNode_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        stubUsers();
        FlowNodeSaveDTO node = node("DEPT_REVIEW", "部门审核", 2);
        node.setRoleKey("dept_leader");
        node.setEnabled(1);
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("至少要有一个启用的节点"));
    }

    @Test
    void saveNodes_emptyNodes_shouldReject() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.emptyList());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("至少要保留一个审批节点"));
    }

    @Test
    void saveNodes_userServiceFailure_shouldRejectAndNotWrite() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        when(userFeignService.listOfInner(any(SysUserDTO.class), anyString()))
                .thenReturn(R.fail("down"));
        FlowNodeSaveDTO node = node("DEPT_REVIEW", "部门审核", 2);
        node.setRoleKey("dept_leader");
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("用户服务暂时不可用"));
        verify(flowMapper, never()).updateById(any(ApprovalFlow.class));
        verify(nodeMapper, never()).delete(any());
        verify(nodeMapper, never()).insert(any(ApprovalFlowNode.class));
    }

    @Test
    void saveNodes_userServiceThrows_shouldRejectAndNotWrite() {
        when(flowMapper.selectOne(any())).thenReturn(flow());
        when(userFeignService.listOfInner(any(SysUserDTO.class), anyString()))
                .thenThrow(new RuntimeException("timeout"));
        FlowNodeSaveDTO node = node("DEPT_REVIEW", "部门审核", 2);
        node.setRoleKey("dept_leader");
        FlowSaveDTO save = new FlowSaveDTO();
        save.setFlowKey("BUDGET_APPLY");
        save.setNodes(Collections.singletonList(node));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveNodes(save));
        assertTrue(ex.getMessage().contains("用户服务暂时不可用"));
        verify(nodeMapper, never()).insert(any(ApprovalFlowNode.class));
    }

    @Test
    void get_shouldAssembleApproversRoleNameAndCount() {
        ApprovalFlow flow = flow();
        when(flowMapper.selectOne(any())).thenReturn(flow);
        stubUsers();
        ApprovalFlowNode roleNode = new ApprovalFlowNode();
        roleNode.setId(1L);
        roleNode.setFlowId(10L);
        roleNode.setSeq(1);
        roleNode.setNodeCode("DEPT_REVIEW");
        roleNode.setNodeName("部门审核");
        roleNode.setApproverType(2);
        roleNode.setRoleKey("dept_leader");
        roleNode.setMultiMode(2);
        roleNode.setEnabled(0);
        ApprovalFlowNode userNode = new ApprovalFlowNode();
        userNode.setId(2L);
        userNode.setFlowId(10L);
        userNode.setSeq(2);
        userNode.setNodeCode("FINANCE_REVIEW");
        userNode.setNodeName("财务审核");
        userNode.setApproverType(1);
        userNode.setApproverIds("3,2");
        userNode.setMultiMode(1);
        userNode.setEnabled(0);
        when(nodeMapper.selectList(any())).thenReturn(Arrays.asList(roleNode, userNode));
        when(applyMapper.selectCount(any())).thenReturn(0L);

        ApprovalFlowVO vo = service.get("BUDGET_APPLY");

        List<FlowNodeConfigVO> nodes = vo.getNodes();
        assertEquals(2, nodes.size());
        assertEquals("dept_leader角色", nodes.get(0).getRoleName());
        assertEquals(2, nodes.get(0).getRoleUserCount());
        assertEquals(Arrays.asList(2L, 3L), nodes.get(1).getApproverIds());
        assertEquals("周雨薇", nodes.get(1).getApprovers().get(0).getNickName());
        assertEquals("李思远", nodes.get(1).getApprovers().get(1).getNickName());
    }

    @Test
    void userOptions_shouldFilterByKeywordAndKeepRoles() {
        stubUsers();
        List<ApprovalUserOptionVO> all = service.userOptions(null);
        assertEquals(3, all.size());
        assertEquals(2L, all.get(0).getUserId());
        assertTrue(all.get(0).getRoleKeys().contains("dept_leader"));

        List<ApprovalUserOptionVO> filtered = service.userOptions("测试");
        assertEquals(1, filtered.size());
        assertEquals("李思远", filtered.get(0).getNickName());
        assertEquals("测试部", filtered.get(0).getDeptName());
    }
}