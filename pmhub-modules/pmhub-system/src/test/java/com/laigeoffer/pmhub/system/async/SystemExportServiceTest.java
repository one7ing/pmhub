package com.laigeoffer.pmhub.system.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.context.SecurityContextHolder;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.system.domain.SysPost;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * system 异步导出提交服务测试：参数清理、登录人透传、复用标记与进度快照。
 */
@ExtendWith(MockitoExtension.class)
class SystemExportServiceTest {

    @Mock
    private AsyncTaskEngine engine;
    @Mock
    private ProgressReporter reporter;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private SystemExportService service;

    @BeforeEach
    void setUp() {
        service = new SystemExportService(engine, objectMapper);
        SysUser user = new SysUser();
        user.setUserId(1L);
        user.setUserName("admin");
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1L);
        loginUser.setUser(user);
        SecurityContextHolder.set(SecurityConstants.LOGIN_USER, loginUser);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.setLocalMap(new HashMap<>());
    }

    @Test
    void shouldCleanParamsAndReturnTaskViewWithProgress() {
        SysPost query = new SysPost();
        query.setPostName("开发");
        query.setPostCode("   ");
        AsyncTaskRecord record = record("task-1", true);
        ProgressSnapshot snapshot = new ProgressSnapshot(1, 10, 10, "PROCESSING", "处理中");
        when(engine.submit(any(AsyncTaskSubmitRequest.class))).thenReturn(record);
        when(engine.getProgressReporter()).thenReturn(reporter);
        when(reporter.snapshot("task-1")).thenReturn(snapshot);

        SysAsyncTask view = service.submit(SysExportBizTypeEnum.SYS_POST_EXPORT, query);

        ArgumentCaptor<AsyncTaskSubmitRequest> captor = ArgumentCaptor.forClass(AsyncTaskSubmitRequest.class);
        verify(engine).submit(captor.capture());
        AsyncTaskSubmitRequest request = captor.getValue();
        assertEquals(1L, request.getUserId());
        assertEquals("admin", request.getUsername());
        assertEquals(SysExportBizTypeEnum.SYS_POST_EXPORT.name(), request.getBizType());
        assertEquals("岗位导出", request.getTaskName());
        assertEquals("开发", request.getParams().get("postName"));
        assertFalse(request.getParams().containsKey("postCode"));
        assertFalse(request.getParams().containsKey("pageNum"));
        assertFalse(request.getParams().containsKey("pageSize"));
        assertFalse(request.getParams().containsKey("params"));
        assertEquals("task-1", view.getTaskId());
        assertEquals("task-1", view.getId());
        assertTrue(view.getReused());
        assertSame(snapshot, view.getProgress());
        assertEquals("RUNNING", view.getStatus());
    }

    @Test
    void shouldRejectNullBizType() {
        assertThrows(ServiceException.class, () -> service.submit(null, new SysPost()));
    }

    @Test
    void shouldAllowEmptyQuery() {
        AsyncTaskRecord record = record("task-2", false);
        when(engine.submit(any(AsyncTaskSubmitRequest.class))).thenReturn(record);
        when(engine.getProgressReporter()).thenReturn(reporter);
        when(reporter.snapshot("task-2")).thenReturn(null);

        SysAsyncTask view = service.submit(SysExportBizTypeEnum.SYS_USER_EXPORT, null);

        ArgumentCaptor<AsyncTaskSubmitRequest> captor = ArgumentCaptor.forClass(AsyncTaskSubmitRequest.class);
        verify(engine).submit(captor.capture());
        assertTrue(captor.getValue().getParams().isEmpty());
        assertEquals("task-2", view.getTaskId());
        assertFalse(view.getReused());
    }

    private AsyncTaskRecord record(String id, boolean reused) {
        AsyncTaskRecord record = new AsyncTaskRecord();
        record.setId(id);
        record.setUserId(1L);
        record.setBizType(SysExportBizTypeEnum.SYS_POST_EXPORT.name());
        record.setTaskName("岗位导出");
        record.setStatus("RUNNING");
        record.setDeleted(0);
        record.setReused(reused);
        return record;
    }
}