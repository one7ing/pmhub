package com.laigeoffer.pmhub.system.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.system.domain.SysPost;
import com.laigeoffer.pmhub.system.service.ISysConfigService;
import com.laigeoffer.pmhub.system.service.ISysDictDataService;
import com.laigeoffer.pmhub.system.service.ISysDictTypeService;
import com.laigeoffer.pmhub.system.service.ISysLogininforService;
import com.laigeoffer.pmhub.system.service.ISysOperLogService;
import com.laigeoffer.pmhub.system.service.ISysPostService;
import com.laigeoffer.pmhub.system.service.ISysRoleService;
import com.laigeoffer.pmhub.system.service.ISysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * system 分页导出 Handler 测试：参数转换、分页落盘、进度上报、空结果与异常分支。
 */
@ExtendWith(MockitoExtension.class)
class SystemExportHandlerTest {

    @Mock
    private ISysUserService userService;
    @Mock
    private ISysRoleService roleService;
    @Mock
    private ISysConfigService configService;
    @Mock
    private ISysDictTypeService dictTypeService;
    @Mock
    private ISysDictDataService dictDataService;
    @Mock
    private ISysPostService postService;
    @Mock
    private ISysOperLogService operLogService;
    @Mock
    private ISysLogininforService logininforService;
    @Mock
    private AsyncTaskResultFileStore resultFileStore;
    @Mock
    private ProgressReporter reporter;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private SystemExportHandler handler;

    @BeforeEach
    void setUp() {
        handler = new SystemExportHandler(userService, roleService, configService, dictTypeService,
                dictDataService, postService, operLogService, logininforService, objectMapper, resultFileStore);
    }

    @Test
    void shouldSupportAllEightSystemExportTypes() {
        List<String> types = handler.supportedBizTypes();
        assertEquals(8, types.size());
        assertTrue(types.contains(SysExportBizTypeEnum.SYS_USER_EXPORT.name()));
        assertTrue(types.contains(SysExportBizTypeEnum.SYS_LOGININFOR_EXPORT.name()));
    }

    @Test
    void shouldExportPagedRowsAndReportProgressWithoutResettingStage() {
        SysPost query = new SysPost();
        query.setPostName("开发");
        SysPost row = new SysPost();
        row.setPostId(1L);
        row.setPostCode("dev");
        row.setPostName("开发");
        when(postService.selectPostList(any(SysPost.class))).thenReturn(new ArrayList<>(List.of(row)));
        when(resultFileStore.save(anyString(), anyString(), any(), any(), anyString(), anyString(),
                eq("system/async-result"), any(InputStream.class))).thenReturn("file-1");

        AsyncTaskContext context = context(SysExportBizTypeEnum.SYS_POST_EXPORT.name());
        context.setParams(new HashMap<>(Map.of("postName", "开发")));

        AsyncTaskExecutionResult result = handler.execute(context);

        assertEquals(1, result.getTotalCount());
        assertEquals(1, result.getSuccessCount());
        assertEquals("file-1", result.getResultFileId());
        verify(reporter).setTotal("abcdefgh1234", 1L);
        verify(reporter).setStage("abcdefgh1234", ProgressStage.PROCESSING);
        verify(reporter).markRange("abcdefgh1234", 0L, 1);
        verify(reporter).setStage("abcdefgh1234", ProgressStage.MERGING);
        ArgumentCaptor<String> fileName = ArgumentCaptor.forClass(String.class);
        verify(resultFileStore).save(anyString(), eq(SysExportBizTypeEnum.SYS_POST_EXPORT.name()), any(), any(),
                anyString(), fileName.capture(), eq("system/async-result"), any(InputStream.class));
        assertEquals("岗位导出_abcdefgh.xlsx", fileName.getValue());
    }

    @Test
    void shouldCompleteProgressWhenExportResultIsEmpty() {
        when(postService.selectPostList(any(SysPost.class))).thenReturn(new ArrayList<>());
        when(resultFileStore.save(anyString(), anyString(), any(), any(), anyString(), anyString(),
                eq("system/async-result"), any(InputStream.class))).thenReturn("file-empty");

        AsyncTaskContext context = context(SysExportBizTypeEnum.SYS_POST_EXPORT.name());
        AsyncTaskExecutionResult result = handler.execute(context);

        assertEquals(0, result.getSuccessCount());
        verify(reporter).setTotal("abcdefgh1234", 1L);
        verify(reporter).mark("abcdefgh1234", 0L);
        verify(resultFileStore).save(anyString(), anyString(), any(), any(), anyString(), anyString(),
                eq("system/async-result"), any(InputStream.class));
    }

    @Test
    void shouldRejectUnsupportedBizType() {
        AsyncTaskContext context = context("UNKNOWN_EXPORT");
        assertThrows(ServiceException.class, () -> handler.execute(context));
    }

    @Test
    void shouldRejectInvalidQueryParams() {
        AsyncTaskContext context = context(SysExportBizTypeEnum.SYS_POST_EXPORT.name());
        context.setParams(new HashMap<>(Map.of("postId", "not-a-number")));
        assertThrows(ServiceException.class, () -> handler.execute(context));
    }

    private AsyncTaskContext context(String bizType) {
        AsyncTaskContext context = new AsyncTaskContext();
        context.setTaskId("abcdefgh1234");
        context.setUserId(1L);
        context.setUsername("admin");
        context.setBizType(bizType);
        context.setTaskName("岗位导出");
        context.setProgressReporter(reporter);
        return context;
    }
}