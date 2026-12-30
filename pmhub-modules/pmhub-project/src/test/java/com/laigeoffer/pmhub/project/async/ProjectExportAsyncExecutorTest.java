package com.laigeoffer.pmhub.project.async;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectResVO;
import com.laigeoffer.pmhub.project.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.InputStream;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目列表异步导出执行器测试：列表筛选复用、进度上报、空数据与结果落盘。
 */
@ExtendWith(MockitoExtension.class)
class ProjectExportAsyncExecutorTest {

    @Mock
    private ProjectService projectService;
    @Mock
    private AsyncTaskResultFileStore resultFileStore;
    @Mock
    private ProgressReporter progressReporter;

    @Test
    void shouldExportProjectListUsingSameFiltersAndReportProgress() {
        ProjectExportAsyncExecutor executor = new ProjectExportAsyncExecutor(projectService, resultFileStore);
        Map<String, Object> params = new HashMap<>();
        params.put("type", "recycle");
        params.put("keyword", " 台账 ");
        params.put("runStage", 1);
        params.put("collegeId", 10);
        AsyncTaskContext context = buildContext(params);

        ProjectResVO first = new ProjectResVO();
        first.setProjectCode("P001");
        first.setProjectName("项目一");
        first.setRunStageName("进行中");
        first.setLeaderName("张三");
        first.setCollegeName("信息学院");
        first.setCloseBeginTime(new Date());
        first.setProjectProcess(new java.math.BigDecimal("66.6"));
        first.setTaskCount(3);
        PageInfo<ProjectResVO> page = new PageInfo<>(List.of(first));
        page.setTotal(1L);
        when(projectService.list(any(ProjectReqVO.class))).thenReturn(page);
        when(resultFileStore.save(eq("task-1"), eq(AsyncTaskService.BIZ_PROJECT_EXPORT), any(),
                eq(1L), eq("admin"), eq("项目列表导出.xlsx"), eq("async/project-export"), any(InputStream.class)))
                .thenReturn("file-1");

        AsyncTaskExecutionResult result = executor.execute(context);

        assertEquals(1, result.getTotalCount());
        assertEquals("file-1", result.getResultFileId());
        ArgumentCaptor<ProjectReqVO> captor = ArgumentCaptor.forClass(ProjectReqVO.class);
        verify(projectService).list(captor.capture());
        ProjectReqVO query = captor.getValue();
        assertEquals("my", query.getType());
        assertEquals("台账", query.getKeyword());
        assertEquals(1, query.getRunStage());
        assertEquals(10L, query.getCollegeId());
        assertEquals(1, query.getPageNum());
        assertEquals(200, query.getPageSize());
        verify(progressReporter).init("task-1", 1L);
        verify(progressReporter).markRange("task-1", 0L, 1L);
        verify(progressReporter).setStage("task-1", ProgressStage.MERGING);
    }

    @Test
    void shouldRejectEmptyProjectExport() {
        ProjectExportAsyncExecutor executor = new ProjectExportAsyncExecutor(projectService, resultFileStore);
        PageInfo<ProjectResVO> emptyPage = new PageInfo<>(Collections.emptyList());
        emptyPage.setTotal(0L);
        when(projectService.list(any(ProjectReqVO.class))).thenReturn(emptyPage);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> executor.execute(buildContext(new HashMap<>())));

        assertEquals("当前筛选条件下没有可导出的项目", ex.getMessage());
        verify(resultFileStore, never()).save(anyString(), anyString(), any(), anyLong(), anyString(),
                anyString(), anyString(), any(InputStream.class));
        verify(progressReporter).init("task-1", 0L);
    }

    private AsyncTaskContext buildContext(Map<String, Object> params) {
        AsyncTaskContext context = new AsyncTaskContext();
        context.setTaskId("task-1");
        context.setUserId(1L);
        context.setUsername("admin");
        context.setBizType(AsyncTaskService.BIZ_PROJECT_EXPORT);
        context.setTaskName("项目列表导出");
        context.setParams(params);
        context.setProgressReporter(progressReporter);
        return context;
    }
}