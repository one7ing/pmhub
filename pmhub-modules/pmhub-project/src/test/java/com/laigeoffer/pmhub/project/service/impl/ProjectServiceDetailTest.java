package com.laigeoffer.pmhub.project.service.impl;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目详情：已删除或不存在的项目不允许继续进入。
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceDetailTest {

    @Mock
    private ProjectMapper projectMapper;

    @InjectMocks
    private ProjectServiceImpl projectService;

    @Test
    void detailShouldThrowWhenProjectMissingOrDeleted() {
        when(projectMapper.detail("deleted-project")).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> projectService.detail("deleted-project"));

        assertEquals("项目不存在或已删除", ex.getMessage());
        verify(projectMapper).detail("deleted-project");
    }
}