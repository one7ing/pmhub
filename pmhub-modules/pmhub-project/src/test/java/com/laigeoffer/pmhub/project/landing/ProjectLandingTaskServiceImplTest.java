package com.laigeoffer.pmhub.project.landing;

import com.laigeoffer.pmhub.api.workflow.ApplyLandingFeignService;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;
import com.laigeoffer.pmhub.project.landing.domain.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.project.landing.exception.LandingTaskException;
import com.laigeoffer.pmhub.project.landing.handler.CreateProjectLandingHandler;
import com.laigeoffer.pmhub.project.landing.handler.ProjectLandingHandler;
import com.laigeoffer.pmhub.project.landing.mapper.ProjectLandingTaskMapper;
import com.laigeoffer.pmhub.project.landing.service.impl.ProjectLandingTaskServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 项目服务落地任务：幂等接收、成功、重试、转人工、人工重试。
 */
@ExtendWith(MockitoExtension.class)
class ProjectLandingTaskServiceImplTest {

    @Mock
    private ProjectLandingTaskMapper taskMapper;
    @Mock
    private ProjectLandingHandler handler;
    @Mock
    private ApplyLandingFeignService applyLandingFeignService;
    @Mock
    private ThreadPoolTaskExecutor executor;

    private ProjectLandingTaskServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProjectLandingTaskServiceImpl(taskMapper, Collections.singletonList(handler),
                applyLandingFeignService, executor);
        ReflectionTestUtils.setField(service, "batchSize", 20);
    }

    @Test
    void acceptNewTaskShouldInsertAndReturnNotDuplicate() {
        LandingTaskSubmitDTO dto = submitDto("a-1");
        doAnswer(invocation -> {
            ProjectLandingTask task = invocation.getArgument(0);
            task.setId("t-1");
            return 1;
        }).when(taskMapper).insert(any(ProjectLandingTask.class));
        when(taskMapper.selectOne(any())).thenReturn(null);

        LandingTaskAcceptVO vo = service.accept(dto);

        assertFalse(vo.getDuplicate());
        assertEquals("t-1", vo.getTaskId());
        assertEquals(0, vo.getStatus());
        verify(executor).execute(any(Runnable.class));
    }

    @Test
    void acceptDuplicateShouldReturnExistingTask() {
        ProjectLandingTask existing = task("t-1", "a-1", 0, 0);
        when(taskMapper.selectOne(any())).thenReturn(existing);

        LandingTaskAcceptVO vo = service.accept(submitDto("a-1"));

        assertTrue(vo.getDuplicate());
        assertEquals("t-1", vo.getTaskId());
        verify(taskMapper, never()).insert(any(ProjectLandingTask.class));
    }

    @Test
    void processCreateProjectSuccessShouldMarkSuccessAndBindProject() {
        ProjectLandingTask task = task("t-1", "a-1", 0, 0);
        task.setPostAction(CreateProjectLandingHandler.POST_ACTION);
        when(taskMapper.selectById("t-1")).thenReturn(task);
        when(taskMapper.claim(eq("t-1"), any(Date.class))).thenReturn(1);
        when(handler.postAction()).thenReturn(CreateProjectLandingHandler.POST_ACTION);
        when(handler.execute(task)).thenReturn("p-1");

        boolean ok = service.processOne("t-1");

        assertTrue(ok);
        verify(taskMapper).markSuccess(eq("t-1"), eq("p-1"), any(Date.class));
        verify(applyLandingFeignService).bindProject(eq("a-1"), eq("p-1"), eq("inner"));
    }

    @Test
    void processClaimFailShouldSkip() {
        ProjectLandingTask task = task("t-1", "a-1", 0, 0);
        when(taskMapper.selectById("t-1")).thenReturn(task);
        when(taskMapper.claim(eq("t-1"), any(Date.class))).thenReturn(0);

        assertFalse(service.processOne("t-1"));
        verify(handler, never()).execute(any());
    }

    @Test
    void retryableFailureShouldKeepPendingWithNextTime() {
        ProjectLandingTask task = task("t-1", "a-1", 0, 0);
        when(taskMapper.selectById("t-1")).thenReturn(task);
        when(taskMapper.claim(eq("t-1"), any(Date.class))).thenReturn(1);
        when(handler.postAction()).thenReturn(CreateProjectLandingHandler.POST_ACTION);
        when(handler.execute(task)).thenThrow(new LandingTaskException("连接超时", true));

        assertFalse(service.processOne("t-1"));

        verify(taskMapper).markFailed(eq("t-1"), eq(0), any(Date.class), eq("连接超时"), isNull());
    }

    @Test
    void nonRetryableFailureShouldMoveToManual() {
        ProjectLandingTask task = task("t-1", "a-1", 0, 1);
        when(taskMapper.selectById("t-1")).thenReturn(task);
        when(taskMapper.claim(eq("t-1"), any(Date.class))).thenReturn(1);
        when(handler.postAction()).thenReturn(CreateProjectLandingHandler.POST_ACTION);
        when(handler.execute(task)).thenThrow(new LandingTaskException("关联项目不存在", false));

        assertFalse(service.processOne("t-1"));

        verify(taskMapper).markFailed(eq("t-1"), eq(2), isNull(), eq("关联项目不存在"), any(Date.class));
    }

    @Test
    void eighthRetryFailureShouldMoveToManual() {
        ProjectLandingTask task = task("t-1", "a-1", 0, 7);
        when(taskMapper.selectById("t-1")).thenReturn(task);
        when(taskMapper.claim(eq("t-1"), any(Date.class))).thenReturn(1);
        when(handler.postAction()).thenReturn(CreateProjectLandingHandler.POST_ACTION);
        when(handler.execute(task)).thenThrow(new LandingTaskException("连接超时", true));

        assertFalse(service.processOne("t-1"));

        verify(taskMapper).markFailed(eq("t-1"), eq(2), isNull(), eq("连接超时"), any(Date.class));
    }

    @Test
    void manualRetryOnlyAllowsFailedStatus() {
        ProjectLandingTask pending = task("t-1", "a-1", 0, 0);
        when(taskMapper.selectById("t-1")).thenReturn(pending);
        assertThrows(ServiceException.class, () -> service.manualRetry("t-1"));

        ProjectLandingTask failed = task("t-2", "a-2", 2, 8);
        when(taskMapper.selectById("t-2")).thenReturn(failed);
        when(taskMapper.resetForRetry("t-2")).thenReturn(1);

        assertTrue(service.manualRetry("t-2"));
        verify(executor).execute(any(Runnable.class));
    }

    private LandingTaskSubmitDTO submitDto(String applyId) {
        LandingTaskSubmitDTO dto = new LandingTaskSubmitDTO();
        dto.setApplyId(applyId);
        dto.setApplyNo("SB202612240001");
        dto.setTypeCode("PROJECT_APPLY");
        dto.setTitle("测试项目");
        dto.setPostAction(CreateProjectLandingHandler.POST_ACTION);
        Map<String, Object> payload = new HashMap<>();
        payload.put("applyId", applyId);
        Map<String, Object> data = new HashMap<>();
        data.put("projectName", "测试项目");
        data.put("leaderId", 1001L);
        payload.put("data", data);
        dto.setPayload(payload);
        return dto;
    }

    private ProjectLandingTask task(String id, String applyId, int status, int retry) {
        ProjectLandingTask task = new ProjectLandingTask();
        task.setId(id);
        task.setApplyId(applyId);
        task.setApplyNo("SB202612240001");
        task.setTypeCode("PROJECT_APPLY");
        task.setTitle("测试项目");
        task.setPostAction(CreateProjectLandingHandler.POST_ACTION);
        task.setPayloadJson("{\"data\":{\"projectName\":\"测试项目\"}}");
        task.setStatus(status);
        task.setRetryCount(retry);
        return task;
    }
}