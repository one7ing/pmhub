package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.context.SecurityContextHolder;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * project 异步任务业务服务测试：提交委托内核、参数校验、下载委托。
 */
@ExtendWith(MockitoExtension.class)
class AsyncTaskServiceImplTest {

    @Mock
    private AsyncTaskEngine engine;
    @Mock
    private ProjectAsyncTaskStore store;
    @Mock
    private FileStorage fileStorage;
    @Mock
    private ProjectFileAccessGuard accessGuard;
    @Mock
    private ProgressReporter progressReporter;

    private AsyncTaskServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AsyncTaskServiceImpl(engine, store, fileStorage, accessGuard);
        LoginUserHolder.login(1L, "admin");
        org.mockito.Mockito.lenient().when(engine.getProgressReporter()).thenReturn(progressReporter);
        org.mockito.Mockito.lenient().when(progressReporter.snapshot(anyString())).thenReturn(new ProgressSnapshot());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.remove();
    }

    @Test
    void shouldDelegateSubmitAndMarkReused() {
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId("task-1");
        record.setReused(true);
        when(engine.submit(any(AsyncTaskSubmitRequest.class))).thenReturn(record);
        AsyncTask entity = new AsyncTask();
        entity.setId("task-1");
        when(store.toEntity(record)).thenReturn(entity);

        AsyncTask result = service.submitTaskExportAll();

        assertEquals("task-1", result.getId());
        assertEquals(Boolean.TRUE, result.getReused());
        ArgumentCaptor<AsyncTaskSubmitRequest> captor = ArgumentCaptor.forClass(AsyncTaskSubmitRequest.class);
        verify(engine).submit(captor.capture());
        assertEquals(AsyncTaskService.BIZ_TASK_EXPORT_ALL, captor.getValue().getBizType());
        assertEquals(1L, captor.getValue().getUserId());
    }

    @Test
    void shouldSubmitProjectExportWithListFiltersAndFixedScope() {
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId("task-project-export");
        when(engine.submit(any(AsyncTaskSubmitRequest.class))).thenReturn(record);
        AsyncTask entity = new AsyncTask();
        entity.setId("task-project-export");
        when(store.toEntity(record)).thenReturn(entity);
        ProjectReqVO query = new ProjectReqVO();
        query.setType("recycle");
        query.setKeyword(" 台账 ");
        query.setLeaderName("张三");
        query.setCollegeId(10L);
        query.setRunStage(1);
        query.setDeadlineStatus("overdue");
        query.setSortField("closeEndTime");
        query.setSortOrder("asc");

        AsyncTask result = service.submitProjectExport(query);

        assertEquals("task-project-export", result.getId());
        ArgumentCaptor<AsyncTaskSubmitRequest> captor = ArgumentCaptor.forClass(AsyncTaskSubmitRequest.class);
        verify(engine).submit(captor.capture());
        AsyncTaskSubmitRequest request = captor.getValue();
        assertEquals(AsyncTaskService.BIZ_PROJECT_EXPORT, request.getBizType());
        assertEquals("my", request.getParams().get("type"));
        assertEquals("台账", request.getParams().get("keyword"));
        assertEquals("张三", request.getParams().get("leaderName"));
        assertEquals(10L, request.getParams().get("collegeId"));
        assertEquals(1, request.getParams().get("runStage"));
        assertEquals("overdue", request.getParams().get("deadlineStatus"));
        assertEquals("closeEndTime", request.getParams().get("sortField"));
        assertEquals("asc", request.getParams().get("sortOrder"));
    }

    @Test
    void shouldRejectSelectedExportWithoutTaskIds() {
        assertThrows(com.laigeoffer.pmhub.base.core.exception.ServiceException.class,
                () -> service.submitSelectedTaskExport(java.util.List.of()));
    }

    @Test
    void shouldCheckMembershipWhenSubmittingSelectedExport() {
        Project project = new Project();
        project.setId("p1");
        when(accessGuard.assertTaskMember("t1")).thenReturn(project);
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId("task-2");
        when(engine.submit(any(AsyncTaskSubmitRequest.class))).thenReturn(record);
        when(store.toEntity(record)).thenReturn(new AsyncTask());

        service.submitSelectedTaskExport(java.util.List.of("t1"));

        ArgumentCaptor<AsyncTaskSubmitRequest> captor = ArgumentCaptor.forClass(AsyncTaskSubmitRequest.class);
        verify(engine).submit(captor.capture());
        assertEquals("p1", captor.getValue().getProjectId());
        assertEquals(AsyncTaskService.BIZ_TASK_EXPORT_SELECTED, captor.getValue().getBizType());
    }

    @Test
    void shouldRejectNonExcelFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes());
        assertThrows(com.laigeoffer.pmhub.base.core.exception.ServiceException.class,
                () -> service.submitTaskImport(file));
    }

    @Test
    void shouldDelegateOpenAndDestroyResult() {
        AsyncResultFileHandle handle = new AsyncResultFileHandle("f1", "a.xlsx", 1L, null);
        when(engine.openResult(eq("task-1"), anyLong())).thenReturn(handle);

        assertSame(handle, service.openResult("task-1"));
        service.destroyAfterDownload("task-1");
        verify(engine).destroyAfterDownload("task-1");
    }

    @Test
    void shouldDelegateCleanExpired() {
        when(engine.cleanExpiredResults()).thenReturn(3);
        assertEquals(3, service.cleanExpiredResults());
    }

    private static final class LoginUserHolder {
        private static void login(Long userId, String username) {
            com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser user =
                    new com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser();
            user.setUserId(userId);
            user.setUserName(username);
            com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser loginUser =
                    new com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser();
            loginUser.setUserId(userId);
            loginUser.setUser(user);
            SecurityContextHolder.set(SecurityConstants.LOGIN_USER, loginUser);
        }
    }
}