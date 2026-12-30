package com.laigeoffer.pmhub.project.service;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 项目文件成员鉴权单元测试。
 *
 * @author pmhub
 */
@ExtendWith(MockitoExtension.class)
class ProjectFileAccessGuardTest {

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectMemberMapper projectMemberMapper;
    @Mock
    private ProjectTaskMapper projectTaskMapper;

    @InjectMocks
    private ProjectFileAccessGuard guard;

    @Test
    void shouldAllowProjectMember() {
        Project project = new Project();
        project.setId("p1");
        project.setDeleted(0);
        when(projectMapper.selectById("p1")).thenReturn(project);
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);

        Project result = guard.assertProjectMember("p1", 1001L);

        assertSame(project, result);
    }

    @Test
    void shouldRejectNonMember() {
        Project project = new Project();
        project.setId("p1");
        project.setDeleted(0);
        when(projectMapper.selectById("p1")).thenReturn(project);
        when(projectMemberMapper.selectCount(any())).thenReturn(0L);

        assertThrows(ServiceException.class, () -> guard.assertProjectMember("p1", 1002L));
    }

    @Test
    void shouldRejectDeletedProject() {
        Project project = new Project();
        project.setId("p1");
        project.setDeleted(1);
        when(projectMapper.selectById("p1")).thenReturn(project);

        assertThrows(ServiceException.class, () -> guard.assertProjectMember("p1", 1001L));
    }

    @Test
    void shouldRejectBlankProjectId() {
        assertThrows(ServiceException.class, () -> guard.assertProjectMember(" ", 1001L));
    }

    @Test
    void shouldRejectAnonymousUser() {
        Project project = new Project();
        project.setId("p1");
        project.setDeleted(0);
        when(projectMapper.selectById("p1")).thenReturn(project);

        assertThrows(ServiceException.class, () -> guard.assertProjectMember("p1", null));
    }
}
