package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyRequest;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 审批通知文案测试：验证审批层按申报类型生成通用通知请求，且异常不向审批链路抛出。
 */
@ExtendWith(MockitoExtension.class)
class ApprovalNotifyServiceImplTest {

    @Mock
    private INotifyService notifyService;

    private ApprovalNotifyServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ApprovalNotifyServiceImpl(notifyService);
    }

    /**
     * 待办通知：接收人为审批人，文案使用预算申报名称而不是项目申报。
     */
    @Test
    void shouldBuildTodoNotifyForBudgetApply() {
        ProjectApply apply = apply();

        service.notifyTodo(apply, 102L, "部门审核");

        NotifyRequest request = captureRequest();
        assertEquals("APPLY_TODO", request.getBizType());
        assertEquals("a-budget-1", request.getBizId());
        assertEquals(2, request.getRound());
        assertEquals(102L, request.getReceiverId());
        assertNull(request.getReceiverName());
        assertEquals("【待办】有一份预算申报待您审核", request.getTitle());
        assertEquals("预算申报【2027年度实验室改造预算】已流转到「部门审核」，请及时处理。",
                request.getContent());
    }

    /**
     * 驳回通知：接收人为发起人，原因写入正文；原因为空时使用占位。
     */
    @Test
    void shouldBuildRejectNotifyWithReason() {
        ProjectApply apply = apply();

        service.notifyReject(apply, "预算缺少明细");

        NotifyRequest request = captureRequest();
        assertEquals("APPLY_REJECT", request.getBizType());
        assertEquals(101L, request.getReceiverId());
        assertEquals("张三", request.getReceiverName());
        assertEquals("【驳回】您的预算申报被驳回", request.getTitle());
        assertEquals("预算申报【2027年度实验室改造预算】未通过审核，原因：预算缺少明细。请修改后重新提交。",
                request.getContent());
    }

    /**
     * 通过通知：使用通用通过文案，不写死项目立项。
     */
    @Test
    void shouldBuildPassNotifyWithoutProjectOnlyWord() {
        ProjectApply apply = apply();

        service.notifyPass(apply);

        NotifyRequest request = captureRequest();
        assertEquals("APPLY_PASS", request.getBizType());
        assertEquals(101L, request.getReceiverId());
        assertEquals("【通过】您的预算申报已通过", request.getTitle());
        assertEquals("预算申报【2027年度实验室改造预算】已通过全部审批。", request.getContent());
    }

    /**
     * 通用通知服务抛异常时，审批通知不向外抛。
     */
    @Test
    void shouldSwallowNotifyException() {
        doThrow(new RuntimeException("notify error")).when(notifyService).send(any(NotifyRequest.class));

        assertDoesNotThrow(() -> service.notifyTodo(apply(), 102L, "部门审核"));
    }

    /**
     * 必要参数缺失时不调用通知服务。
     */
    @Test
    void shouldSkipWhenRequiredParamsMissing() {
        service.notifyTodo(apply(), null, "部门审核");
        service.notifyTodo(apply(), 102L, " ");
        ProjectApply noLeader = apply();
        noLeader.setLeaderId(null);
        service.notifyReject(noLeader, "x");

        verifyNoInteractions(notifyService);
    }

    private NotifyRequest captureRequest() {
        ArgumentCaptor<NotifyRequest> captor = ArgumentCaptor.forClass(NotifyRequest.class);
        verify(notifyService).send(captor.capture());
        return captor.getValue();
    }

    private ProjectApply apply() {
        ProjectApply apply = new ProjectApply();
        apply.setId("a-budget-1");
        apply.setTypeCode("BUDGET_APPLY");
        apply.setTitle("2027年度实验室改造预算");
        apply.setProjectName("旧项目名");
        apply.setLeaderId(101L);
        apply.setLeaderName("张三");
        apply.setRound(2);
        return apply;
    }
}