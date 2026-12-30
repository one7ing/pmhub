package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.LocalProgressReporter;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectMember;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskExcelVO;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectStageMapper;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务异步导入执行器测试（适配公共异步任务内核上下文与结果文件 SPI）。
 */
@ExtendWith(MockitoExtension.class)
class TaskImportAsyncExecutorTest {

    @Mock
    private ProjectTaskService projectTaskService;
    @Mock
    private ProjectFileAccessGuard accessGuard;
    @Mock
    private UserFeignService userFeignService;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectMemberMapper projectMemberMapper;
    @Mock
    private ProjectStageMapper projectStageMapper;
    @Mock
    private FileStorage fileStorage;
    @Mock
    private AsyncTaskResultFileStore resultFileStore;

    private TaskImportAsyncExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new TaskImportAsyncExecutor(projectTaskService, accessGuard, userFeignService,
                projectMapper, projectMemberMapper, projectStageMapper, fileStorage, resultFileStore);
    }

    @Test
    void shouldRejectMissingStorageKey() {
        AsyncTaskContext context = context(null);
        assertThrows(ServiceException.class, () -> executor.execute(context));
        verify(fileStorage, never()).open(anyString());
    }

    @Test
    void shouldImportValidRowAndNotGenerateErrorReport() throws Exception {
        TaskExcelVO row = row("MH2026", "合法任务", "2", "zhangsan");
        prepareValidDependencies();
        when(fileStorage.open("source-key")).thenReturn(new ByteArrayInputStream(writeExcel(row)));

        AsyncTaskExecutionResult result = executor.execute(context("source-key"));

        assertEquals(1, result.getTotalCount());
        assertEquals(1, result.getSuccessCount());
        assertEquals(0, result.getFailCount());
        assertNull(result.getErrorFileId());
        verify(projectTaskService).importTask(any());
        verify(resultFileStore, never()).save(any(), any(), any(), any(), any(), any(), any(), any());
        verify(fileStorage).delete("source-key");
    }

    @Test
    void shouldCollectInvalidRowAndGenerateErrorReport() throws Exception {
        TaskExcelVO row = row("NOT_EXIST", "错误任务", "2", "zhangsan");
        when(projectMapper.selectList(any())).thenReturn(List.of());
        when(fileStorage.open("source-key")).thenReturn(new ByteArrayInputStream(writeExcel(row)));
        when(resultFileStore.save(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn("error-file-id");

        AsyncTaskExecutionResult result = executor.execute(context("source-key"));

        assertEquals(1, result.getTotalCount());
        assertEquals(0, result.getSuccessCount());
        assertEquals(1, result.getFailCount());
        assertEquals("error-file-id", result.getErrorFileId());
        verify(resultFileStore).save(any(), any(), any(), any(), any(), any(), any(), any());
        verify(projectTaskService, never()).importTask(any());
    }

    @Test
    void shouldRejectInvalidExcelAndDeleteSource() {
        when(fileStorage.open("source-key"))
                .thenReturn(new ByteArrayInputStream("not-an-xlsx".getBytes()));

        assertThrows(ServiceException.class, () -> executor.execute(context("source-key")));

        verify(projectTaskService, never()).importTask(any());
        verify(fileStorage).delete("source-key");
    }

    @Test
    void shouldRejectMismatchedTemplateHeader() {
        byte[] bytes;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            EasyExcel.write(out).head(List.of(List.of("错误表头"))).sheet("任务").doWrite(List.of(List.of("错误数据")));
            bytes = out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        when(fileStorage.open("source-key")).thenReturn(new ByteArrayInputStream(bytes));

        assertThrows(ServiceException.class, () -> executor.execute(context("source-key")));
        verify(projectTaskService, never()).importTask(any());
        verify(fileStorage).delete("source-key");
    }

    private void prepareValidDependencies() {
        Project project = new Project();
        project.setId("project-1");
        project.setProjectCode("MH2026");
        project.setDeleted(0);
        when(projectMapper.selectList(any())).thenReturn(List.of(project));

        SysUser sysUser = new SysUser();
        sysUser.setUserId(100L);
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(100L);
        loginUser.setUser(sysUser);
        when(userFeignService.info(anyString(), anyString())).thenReturn(R.ok(loginUser));

        ProjectMember member = new ProjectMember();
        member.setUserId(100L);
        when(projectMemberMapper.selectList(any())).thenReturn(List.of(member));
        when(projectStageMapper.selectCount(any())).thenReturn(1L);
    }

    private TaskExcelVO row(String code, String name, String priority, String username) {
        TaskExcelVO row = new TaskExcelVO();
        row.setProjectCode(code);
        row.setTaskName(name);
        row.setTaskPriority(priority);
        row.setUsername(username);
        row.setBeginTime("2026-12-16");
        row.setEndTime("2026-12-20");
        row.setCloseTime("2026-12-21 18:00:00");
        return row;
    }

    private byte[] writeExcel(TaskExcelVO... rows) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            new ExcelUtil<>(TaskExcelVO.class).exportExcel(out, List.of(rows), "任务");
            return out.toByteArray();
        }
    }

    private AsyncTaskContext context(String storageKey) {
        AsyncTaskContext context = new AsyncTaskContext();
        context.setTaskId("import-task-1");
        context.setUserId(1L);
        context.setUsername("admin");
        context.setBizType(AsyncTaskService.BIZ_TASK_IMPORT);
        context.setParams(storageKey == null ? Map.of()
                : Map.of("storageKey", storageKey, "originalName", "tasks.xlsx"));
        context.setProgressReporter(new LocalProgressReporter());
        return context;
    }
}