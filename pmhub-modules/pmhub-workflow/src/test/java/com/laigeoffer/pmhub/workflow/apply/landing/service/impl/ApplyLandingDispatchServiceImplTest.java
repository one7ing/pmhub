package com.laigeoffer.pmhub.workflow.apply.landing.service.impl;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import com.laigeoffer.pmhub.workflow.apply.landing.domain.ApplyLandingDispatch;
import com.laigeoffer.pmhub.workflow.apply.landing.mapper.ApplyLandingDispatchMapper;
import com.laigeoffer.pmhub.workflow.apply.landing.service.ApplyLandingPayloadBuilder;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 申报服务落地投递：创建快照、幂等、投递成功、退避重试、转人工和人工重投。
 */
@ExtendWith(MockitoExtension.class)
class ApplyLandingDispatchServiceImplTest {

    @Mock
    private ApplyLandingDispatchMapper dispatchMapper;
    @Mock
    private ProjectApplyMapper applyMapper;
    @Mock
    private IApprovalFlowService approvalFlowService;
    @Mock
    private ApplyLandingPayloadBuilder payloadBuilder;
    @Mock
    private ProjectFeignService projectFeignService;
    @Mock
    private ThreadPoolTaskExecutor executor;

    private ApplyLandingDispatchServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ApplyLandingDispatchServiceImpl(dispatchMapper, applyMapper, approvalFlowService,
                payloadBuilder, projectFeignService, executor);
        ReflectionTestUtils.setField(service, "batchSize", 20);
    }

    @Test
    void createForApproved_noneActionShouldNotInsert() {
        ProjectApply apply = apply();
        ApprovalTypeVO type = type(PostActionEnum.NONE.getCode());
        when(applyMapper.selectById("a1")).thenReturn(apply);
        when(dispatchMapper.selectOne(any())).thenReturn(null);
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(type);

        assertNull(service.createForApproved("a1"));
        verify(dispatchMapper, never()).insert(any(ApplyLandingDispatch.class));
    }

    @Test
    void createForApproved_shouldInsertPendingDispatch() {
        ProjectApply apply = apply();
        ApprovalTypeVO type = type(PostActionEnum.CREATE_PROJECT.getCode());
        when(applyMapper.selectById("a1")).thenReturn(apply);
        when(dispatchMapper.selectOne(any())).thenReturn(null);
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(type);
        Map<String, Object> payload = new HashMap<>();
        payload.put("applyId", "a1");
        payload.put("data", new HashMap<>());
        when(payloadBuilder.build(apply, type)).thenReturn(payload);
        doAnswer(invocation -> {
            ApplyLandingDispatch d = invocation.getArgument(0);
            d.setId("d1");
            return 1;
        }).when(dispatchMapper).insert(any(ApplyLandingDispatch.class));

        String id = service.createForApproved("a1");

        assertEquals("d1", id);
        ArgumentCaptor<ApplyLandingDispatch> captor = ArgumentCaptor.forClass(ApplyLandingDispatch.class);
        verify(dispatchMapper).insert(captor.capture());
        assertEquals("a1", captor.getValue().getApplyId());
        assertEquals(PostActionEnum.CREATE_PROJECT.getCode(), captor.getValue().getPostAction());
        assertEquals(0, captor.getValue().getStatus());
        assertEquals(0, captor.getValue().getRetryCount());
    }

    @Test
    void createForApproved_duplicateShouldReturnExisting() {
        ProjectApply apply = apply();
        ApplyLandingDispatch existing = dispatch("d1", 0, 0);
        when(applyMapper.selectById("a1")).thenReturn(apply);
        when(dispatchMapper.selectOne(any())).thenReturn(existing);

        assertEquals("d1", service.createForApproved("a1"));
        verify(dispatchMapper, never()).insert(any(ApplyLandingDispatch.class));
    }

    @Test
    void dispatchOne_successShouldMarkDelivered() {
        ApplyLandingDispatch dispatch = dispatch("d1", 0, 0);
        when(dispatchMapper.selectById("d1")).thenReturn(dispatch);
        when(dispatchMapper.claim(eq("d1"), any(Date.class))).thenReturn(1);
        LandingTaskAcceptVO accept = new LandingTaskAcceptVO();
        accept.setTaskId("t1");
        accept.setDuplicate(false);
        when(projectFeignService.submitLandingTask(any(LandingTaskSubmitDTO.class), eq("inner")))
                .thenReturn(R.ok(accept));

        assertTrue(service.dispatchOne("d1"));
        verify(dispatchMapper).markDelivered(eq("d1"), any(Date.class));
    }

    @Test
    void dispatchOne_claimFailedShouldSkip() {
        ApplyLandingDispatch dispatch = dispatch("d1", 0, 0);
        when(dispatchMapper.selectById("d1")).thenReturn(dispatch);
        when(dispatchMapper.claim(eq("d1"), any(Date.class))).thenReturn(0);

        assertFalse(service.dispatchOne("d1"));
        verify(projectFeignService, never()).submitLandingTask(any(), anyString());
    }

    @Test
    void dispatchOne_failureShouldBackoffAndStayPending() {
        ApplyLandingDispatch dispatch = dispatch("d1", 0, 0);
        when(dispatchMapper.selectById("d1")).thenReturn(dispatch);
        when(dispatchMapper.claim(eq("d1"), any(Date.class))).thenReturn(1);
        when(projectFeignService.submitLandingTask(any(LandingTaskSubmitDTO.class), eq("inner")))
                .thenReturn(R.fail(500, "project 服务不可用"));

        assertFalse(service.dispatchOne("d1"));
        verify(dispatchMapper).markFailed(eq("d1"), eq(0), any(Date.class), eq("project 服务不可用"));
    }

    @Test
    void dispatchOne_eighthFailureShouldMoveToManual() {
        ApplyLandingDispatch dispatch = dispatch("d1", 0, 7);
        when(dispatchMapper.selectById("d1")).thenReturn(dispatch);
        when(dispatchMapper.claim(eq("d1"), any(Date.class))).thenReturn(1);
        when(projectFeignService.submitLandingTask(any(LandingTaskSubmitDTO.class), eq("inner")))
                .thenReturn(R.fail(500, "project 服务不可用"));

        assertFalse(service.dispatchOne("d1"));
        verify(dispatchMapper).markFailed(eq("d1"), eq(2), isNull(), eq("project 服务不可用"));
    }

    @Test
    void resend_onlyManualStatusAllowed() {
        ApplyLandingDispatch pending = dispatch("d1", 0, 0);
        when(dispatchMapper.selectById("d1")).thenReturn(pending);
        assertThrows(ServiceException.class, () -> service.resend("d1"));

        ApplyLandingDispatch manual = dispatch("d2", 2, 8);
        when(dispatchMapper.selectById("d2")).thenReturn(manual);
        when(dispatchMapper.resetForResend("d2")).thenReturn(1);

        assertTrue(service.resend("d2"));
        verify(executor).execute(any(Runnable.class));
    }

    private ProjectApply apply() {
        ProjectApply apply = new ProjectApply();
        apply.setId("a1");
        apply.setApplyNo("SB001");
        apply.setTypeCode("PROJECT_APPLY");
        apply.setProjectName("测试项目");
        return apply;
    }

    private ApprovalTypeVO type(String postAction) {
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setFlowKey("PROJECT_APPLY");
        type.setPostAction(postAction);
        return type;
    }

    private ApplyLandingDispatch dispatch(String id, int status, int retry) {
        ApplyLandingDispatch dispatch = new ApplyLandingDispatch();
        dispatch.setId(id);
        dispatch.setApplyId("a1");
        dispatch.setApplyNo("SB001");
        dispatch.setTypeCode("PROJECT_APPLY");
        dispatch.setTitle("测试项目");
        dispatch.setPostAction(PostActionEnum.CREATE_PROJECT.getCode());
        dispatch.setPayloadJson("{\"applyId\":\"a1\",\"data\":{}}");
        dispatch.setStatus(status);
        dispatch.setRetryCount(retry);
        return dispatch;
    }
}