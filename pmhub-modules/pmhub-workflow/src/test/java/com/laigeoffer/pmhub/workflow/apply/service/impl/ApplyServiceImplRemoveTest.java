package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyApprovalService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyFileService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyFormService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyScopeResolver;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyOutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 申报记录删除测试：覆盖草稿/驳回可删、审批中/已通过不可删、非本人与非法入参。
 */
@ExtendWith(MockitoExtension.class)
class ApplyServiceImplRemoveTest {

    @Mock
    private ProjectApplyMapper applyMapper;
    @Mock
    private ApprovalNodeMapper nodeMapper;
    @Mock
    private NotifyOutboxMapper notifyOutboxMapper;
    @Mock
    private IApprovalFlowService approvalFlowService;
    @Mock
    private ApplyApprovalService approvalService;
    @Mock
    private ApplyFileService applyFileService;
    @Mock
    private ApplyScopeResolver scopeResolver;
    @Mock
    private ApplyFormService applyFormService;
    @Mock
    private FormSchemaCodec formSchemaCodec;
    @Mock
    private ProjectFeignService projectFeignService;

    @InjectMocks
    private ApplyServiceImpl service;

    private LoginUser me;

    @BeforeEach
    void setUp() {
        me = new LoginUser();
        me.setUserId(1L);
        me.setNickName("周滔");
    }

    private ProjectApply apply(String status, Long leaderId) {
        ProjectApply apply = new ProjectApply();
        apply.setId("a1");
        apply.setStatus(status);
        apply.setLeaderId(leaderId);
        return apply;
    }

    @Test
    void remove_draft_shouldDeleteFilesAndApply() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply(ApplyStatusEnum.DRAFT.getCode(), 1L));

        service.remove("a1", me);

        verify(applyFileService).deleteByApplyId("a1");
        verify(applyMapper).deleteById("a1");
    }

    @Test
    void remove_rejected_shouldDeleteFilesAndApply() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply(ApplyStatusEnum.REJECTED.getCode(), 1L));

        service.remove("a1", me);

        verify(applyFileService).deleteByApplyId("a1");
        verify(applyMapper).deleteById("a1");
    }

    @Test
    void remove_pending_shouldReject() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply(ApplyStatusEnum.PENDING.getCode(), 1L));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.remove("a1", me));

        assertEquals("当前是【审批中】，不能删除", ex.getMessage());
        verify(applyFileService, never()).deleteByApplyId("a1");
        verify(applyMapper, never()).deleteById("a1");
    }

    @Test
    void remove_approved_shouldReject() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply(ApplyStatusEnum.APPROVED.getCode(), 1L));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.remove("a1", me));

        assertEquals("当前是【已通过】，不能删除", ex.getMessage());
        verify(applyMapper, never()).deleteById("a1");
    }

    @Test
    void remove_otherApplicant_shouldReject() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(apply(ApplyStatusEnum.DRAFT.getCode(), 2L));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.remove("a1", me));

        assertEquals("只能删除自己的申报", ex.getMessage());
        verify(applyFileService, never()).deleteByApplyId("a1");
    }

    @Test
    void remove_missingApply_shouldReject() {
        when(applyMapper.selectByIdForUpdate("a1")).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.remove("a1", me));

        assertEquals("申报单不存在", ex.getMessage());
    }

    @Test
    void remove_blankId_shouldReject() {
        ServiceException ex = assertThrows(ServiceException.class, () -> service.remove(" ", me));

        assertEquals("申报单 id 不能为空", ex.getMessage());
        verify(applyMapper, never()).selectByIdForUpdate(" ");
    }
}