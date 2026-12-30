package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlow;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeStatusDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormOptionDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeBriefVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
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
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审批类型管理服务测试。
 */
@ExtendWith(MockitoExtension.class)
class ApprovalFlowServiceImplTypeTest {

    @Mock
    private ApprovalFlowMapper flowMapper;

    @Mock
    private ApprovalFlowNodeMapper nodeMapper;

    @Mock
    private ProjectApplyMapper applyMapper;

    @Mock
    private UserFeignService userFeignService;

    private FormSchemaCodec codec;

    private TestableService service;

    private final LoginUser admin = adminUser();

    private static LoginUser adminUser() {
        com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser sysUser =
                new com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser();
        sysUser.setUserId(1L);
        sysUser.setUserName("admin");
        sysUser.setNickName("管理员");
        LoginUser user = new LoginUser();
        user.setUserId(1L);
        user.setUser(sysUser);
        return user;
    }

    /**
     * 绕过静态安全上下文，直接注入管理员用于业务逻辑测试。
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

    @BeforeEach
    void setUp() {
        codec = new FormSchemaCodec(new ObjectMapper());
        service = new TestableService(flowMapper, nodeMapper, applyMapper, codec,
                new FormSchemaValidator(), userFeignService, admin);
    }

    private FormFieldDTO selectField(String key) {
        FormFieldDTO field = new FormFieldDTO();
        field.setKey(key);
        field.setLabel("类别");
        field.setType("select");
        field.setRequired(true);
        field.setOptions(Arrays.asList(new FormOptionDTO("研发", "RD"), new FormOptionDTO("市场", "MK")));
        return field;
    }

    private ApprovalTypeSaveDTO travelDto() {
        ApprovalTypeSaveDTO dto = new ApprovalTypeSaveDTO();
        dto.setFlowKey("TRAVEL_APPLY");
        dto.setFlowName("差旅申报");
        FormFieldDTO amount = new FormFieldDTO();
        amount.setKey("amount");
        amount.setLabel("金额");
        amount.setType("number");
        amount.setRequired(true);
        FormFieldDTO reason = new FormFieldDTO();
        reason.setKey("reason");
        reason.setLabel("事由");
        reason.setType("textarea");
        dto.setFormSchema(Arrays.asList(selectField("category"), amount, reason));
        dto.setPostAction("NONE");
        return dto;
    }

    @Test
    void createTypePersistsNormalizedSchemaAndDefaults() {
        when(flowMapper.selectCount(any())).thenReturn(0L);
        ApprovalTypeSaveDTO dto = travelDto();

        service.saveType(dto);

        ArgumentCaptor<ApprovalFlow> captor = ArgumentCaptor.forClass(ApprovalFlow.class);
        verify(flowMapper).insert(captor.capture());
        ApprovalFlow saved = captor.getValue();
        assertEquals("TRAVEL_APPLY", saved.getFlowKey());
        assertEquals("差旅申报", saved.getFlowName());
        assertEquals(0, saved.getStatus());
        assertEquals(0, saved.getBuiltIn());
        assertEquals("NONE", saved.getPostAction());
        assertEquals("admin", saved.getCreatedBy());
        assertNotNull(saved.getFormSchema());
        assertEquals(3, codec.readSchema(saved.getFormSchema()).size());
    }

    @Test
    void createDuplicateTypeCodeRejected() {
        when(flowMapper.selectCount(any())).thenReturn(1L);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(travelDto()));
        assertTrue(ex.getMessage().contains("已存在"));
        verify(flowMapper, never()).insert(any());
    }

    @Test
    void createTypeWithInvalidPostConfigRejected() {
        when(flowMapper.selectCount(any())).thenReturn(0L);
        ApprovalTypeSaveDTO dto = travelDto();
        dto.setPostAction("UPDATE_PROJECT_BUDGET");
        Map<String, Object> config = new HashMap<>();
        config.put("projectField", "missingField");
        config.put("amountField", "amount");
        dto.setPostConfig(config);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(dto));
        assertTrue(ex.getMessage().contains("projectField"));
    }

    @Test
    void createTypeWithDuplicateFieldKeyRejected() {
        when(flowMapper.selectCount(any())).thenReturn(0L);
        ApprovalTypeSaveDTO dto = travelDto();
        dto.setFormSchema(Arrays.asList(selectField("category"), selectField("category")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(dto));
        assertTrue(ex.getMessage().contains("重复"));
    }

    @Test
    void createTypeWithSelectNoOptionsRejected() {
        when(flowMapper.selectCount(any())).thenReturn(0L);
        ApprovalTypeSaveDTO dto = travelDto();
        FormFieldDTO bad = new FormFieldDTO();
        bad.setKey("type");
        bad.setLabel("类型");
        bad.setType("select");
        dto.setFormSchema(Collections.singletonList(bad));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(dto));
        assertTrue(ex.getMessage().contains("选项"));
    }

    @Test
    void createTypeWithDependencyExceptionDoesNotInsert() {
        when(flowMapper.selectCount(any())).thenThrow(new DataAccessResourceFailureException("db down"));
        assertThrows(DataAccessResourceFailureException.class, () -> service.saveType(travelDto()));
        verify(flowMapper, never()).insert(any());
    }

    @Test
    void updateBuiltInTypeNameAllowedButSchemaChangeRejected() {
        ApprovalFlow stored = new ApprovalFlow();
        stored.setId(1L);
        stored.setFlowKey("PROJECT_APPLY");
        stored.setFlowName("项目申报审批流");
        stored.setStatus(0);
        stored.setBuiltIn(1);
        stored.setPostAction("CREATE_PROJECT");
        stored.setFormSchema(codec.writeSchema(Collections.singletonList(selectField("category"))));
        when(flowMapper.selectById(1L)).thenReturn(stored);

        // 只改名称和备注应成功
        ApprovalTypeSaveDTO ok = new ApprovalTypeSaveDTO();
        ok.setId(1L);
        ok.setFlowKey("PROJECT_APPLY");
        ok.setFlowName("项目申报");
        ok.setStatus(0);
        ok.setRemark("改名");
        ok.setPostAction("CREATE_PROJECT");
        ok.setFormSchema(Collections.singletonList(selectField("category")));
        service.saveType(ok);
        verify(flowMapper, times(1)).updateById(stored);
        assertEquals("项目申报", stored.getFlowName());

        // 改表单结构必须被拒
        ApprovalTypeSaveDTO bad = new ApprovalTypeSaveDTO();
        bad.setId(1L);
        bad.setFlowKey("PROJECT_APPLY");
        bad.setFlowName("项目申报");
        bad.setStatus(0);
        bad.setPostAction("CREATE_PROJECT");
        bad.setFormSchema(Collections.emptyList());
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(bad));
        assertTrue(ex.getMessage().contains("内置"));
    }

    @Test
    void updateCustomTypeChangeFlowKeyRejected() {
        ApprovalFlow stored = new ApprovalFlow();
        stored.setId(5L);
        stored.setFlowKey("CUSTOM_A");
        stored.setBuiltIn(0);
        when(flowMapper.selectById(5L)).thenReturn(stored);
        ApprovalTypeSaveDTO dto = travelDto();
        dto.setId(5L);
        dto.setFlowKey("CUSTOM_B");
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveType(dto));
        assertTrue(ex.getMessage().contains("不可修改"));
    }

    @Test
    void deleteBuiltInTypeRejected() {
        ApprovalFlow stored = new ApprovalFlow();
        stored.setId(1L);
        stored.setFlowKey("PROJECT_APPLY");
        stored.setBuiltIn(1);
        when(flowMapper.selectById(1L)).thenReturn(stored);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.deleteType(1L));
        assertTrue(ex.getMessage().contains("内置"));
        verify(flowMapper, never()).deleteById(any());
    }

    @Test
    void deleteTypeWithExistingAppliesRejected() {
        ApprovalFlow stored = new ApprovalFlow();
        stored.setId(9L);
        stored.setFlowKey("CUSTOM_A");
        stored.setBuiltIn(0);
        when(flowMapper.selectById(9L)).thenReturn(stored);
        when(applyMapper.selectCount(any())).thenReturn(2L);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.deleteType(9L));
        assertTrue(ex.getMessage().contains("已有申报单"));
        verify(flowMapper, never()).deleteById(any());
    }

    @Test
    void deleteUnusedCustomTypeRemovesNodesAndFlow() {
        ApprovalFlow stored = new ApprovalFlow();
        stored.setId(9L);
        stored.setFlowKey("CUSTOM_A");
        stored.setBuiltIn(0);
        when(flowMapper.selectById(9L)).thenReturn(stored);
        when(applyMapper.selectCount(any())).thenReturn(0L);

        service.deleteType(9L);

        verify(nodeMapper).delete(any());
        verify(flowMapper).deleteById(9L);
    }

    @Test
    void changeStatusRejectsInvalidValue() {
        ApprovalTypeStatusDTO dto = new ApprovalTypeStatusDTO();
        dto.setId(2L);
        dto.setStatus(3);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.changeTypeStatus(dto.getId(), dto.getStatus()));
        assertTrue(ex.getMessage().contains("0 启用或 1 停用"));
    }

    @Test
    void listEnabledReturnsBriefOnlyEnabled() {
        ApprovalFlow flow = new ApprovalFlow();
        flow.setFlowKey("BUDGET_APPLY");
        flow.setFlowName("预算申报审批流");
        flow.setBuiltIn(1);
        flow.setPostAction("UPDATE_PROJECT_BUDGET");
        flow.setFormSchema(codec.writeSchema(Collections.singletonList(selectField("projectId"))));
        when(flowMapper.selectList(any())).thenReturn(Collections.singletonList(flow));

        List<ApprovalTypeBriefVO> result = service.listEnabledTypes();

        assertEquals(1, result.size());
        assertEquals("BUDGET_APPLY", result.get(0).getFlowKey());
        assertEquals(1, result.get(0).getFormSchema().size());
    }

    @Test
    void listTypesRejectsInvalidStatusFilter() {
        ServiceException ex = assertThrows(ServiceException.class, () -> service.listTypes("", 5));
        assertTrue(ex.getMessage().contains("0 启用或 1 停用"));
    }

    @Test
    void getTypeFillsCountsAndNodes() {
        ApprovalFlow flow = new ApprovalFlow();
        flow.setId(2L);
        flow.setFlowKey("BUDGET_APPLY");
        flow.setFlowName("预算申报审批流");
        flow.setStatus(0);
        flow.setBuiltIn(1);
        flow.setPostAction("UPDATE_PROJECT_BUDGET");
        flow.setFormSchema(codec.writeSchema(Collections.singletonList(selectField("projectId"))));
        when(flowMapper.selectOne(any())).thenReturn(flow);
        when(nodeMapper.selectList(any())).thenReturn(Collections.emptyList());
        // 依次用于 pendingCount / applyCount
        when(applyMapper.selectCount(any())).thenReturn(3L).thenReturn(10L);

        ApprovalTypeVO vo = service.getType("BUDGET_APPLY");

        assertEquals("BUDGET_APPLY", vo.getFlowKey());
        assertEquals(3L, vo.getPendingCount());
        assertEquals(10L, vo.getApplyCount());
        assertEquals(1, vo.getFormSchema().size());
        assertTrue(vo.getNodes().isEmpty());
    }
}