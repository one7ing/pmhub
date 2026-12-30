package com.laigeoffer.pmhub.project.service.impl;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.context.SecurityContextHolder;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目级到期统计：数据范围、返回值归一化与依赖异常测试。
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceDeadlineStatsTest {

    private static final Long CURRENT_USER_ID = 30L;

    @Mock
    private ProjectMapper projectMapper;

    @InjectMocks
    private ProjectServiceImpl projectService;

    @BeforeEach
    void setUp() {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(CURRENT_USER_ID);
        SecurityContextHolder.set(SecurityConstants.LOGIN_USER, loginUser);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.remove();
    }

    @Test
    void countProjectDeadlineStatsShouldUseSelfScopeAndReadNumbers() {
        Map<String, Object> row = new HashMap<>();
        row.put("overdueProjectNum", 2L);
        row.put("dueSoonProjectNum", 3);
        when(projectMapper.countProjectDeadlineStats(any(ProjectReqVO.class), eq(CURRENT_USER_ID), eq(DataScopes.SELF)))
                .thenReturn(row);

        Map<String, Long> result = projectService.countProjectDeadlineStats();

        assertEquals(2L, result.get("overdueProjectNum"));
        assertEquals(3L, result.get("dueSoonProjectNum"));
        verify(projectMapper).countProjectDeadlineStats(any(ProjectReqVO.class), eq(CURRENT_USER_ID), eq(DataScopes.SELF));
    }

    @Test
    void countProjectDeadlineStatsShouldReturnZeroWhenRowIsNull() {
        when(projectMapper.countProjectDeadlineStats(any(ProjectReqVO.class), eq(CURRENT_USER_ID), eq(DataScopes.SELF)))
                .thenReturn(null);

        Map<String, Long> result = projectService.countProjectDeadlineStats();

        assertEquals(0L, result.get("overdueProjectNum"));
        assertEquals(0L, result.get("dueSoonProjectNum"));
    }

    @Test
    void countProjectDeadlineStatsShouldSupportLowercaseAliasAndNullValue() {
        Map<String, Object> row = new HashMap<>();
        row.put("overdueprojectnum", 4L);
        row.put("dueSoonProjectNum", null);
        when(projectMapper.countProjectDeadlineStats(any(ProjectReqVO.class), eq(CURRENT_USER_ID), eq(DataScopes.SELF)))
                .thenReturn(row);

        Map<String, Long> result = projectService.countProjectDeadlineStats();

        assertEquals(4L, result.get("overdueProjectNum"));
        assertEquals(0L, result.get("dueSoonProjectNum"));
    }

    @Test
    void countProjectDeadlineStatsShouldPropagateMapperException() {
        when(projectMapper.countProjectDeadlineStats(any(ProjectReqVO.class), eq(CURRENT_USER_ID), eq(DataScopes.SELF)))
                .thenThrow(new IllegalStateException("db unavailable"));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> projectService.countProjectDeadlineStats());
        assertEquals("db unavailable", ex.getMessage());
    }
}