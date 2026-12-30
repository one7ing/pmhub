package com.laigeoffer.pmhub.project.service.impl;

import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskExportVO;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务导出参数处理测试。
 */
@ExtendWith(MockitoExtension.class)
class ProjectTaskServiceImplExportTest {

    @Mock
    private ProjectTaskMapper projectTaskMapper;

    @InjectMocks
    private ProjectTaskServiceImpl projectTaskService;

    @Test
    void shouldPassMutableArrayListToMapperWhenExportSelectedTasks() {
        when(projectTaskMapper.export(anyList())).thenReturn(Collections.<TaskExportVO>emptyList());

        List<TaskExportVO> result = projectTaskService.export("task-1,task-2");

        ArgumentCaptor<List<String>> idCaptor = ArgumentCaptor.forClass(List.class);
        verify(projectTaskMapper).export(idCaptor.capture());
        assertEquals(List.of("task-1", "task-2"), idCaptor.getValue());
        assertTrue(idCaptor.getValue() instanceof ArrayList,
                "应传普通 ArrayList，避免 JDK17 OGNL 访问 Arrays$ArrayList 失败");
        assertTrue(result.isEmpty());
    }
}
