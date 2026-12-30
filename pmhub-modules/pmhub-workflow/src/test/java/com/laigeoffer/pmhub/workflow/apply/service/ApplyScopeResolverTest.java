package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyScope;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApproverResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 申报数据范围与查看权限测试：范围由 dataScope/scopeDeptIds 驱动，不再按业务 role_key 判断。
 */
@ExtendWith(MockitoExtension.class)
class ApplyScopeResolverTest {

    @Mock
    private ApproverResolver approverResolver;

    @Mock
    private ApprovalNodeMapper nodeMapper;

    private ApplyScopeResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new ApplyScopeResolver(approverResolver, nodeMapper);
    }

    private LoginUser user(Long userId, Long deptId, String dataScope, Long... deptIds) {
        LoginUser u = new LoginUser();
        u.setUserId(userId);
        u.setDeptId(deptId);
        u.setDataScope(dataScope);
        u.setScopeDeptIds(deptIds == null ? Collections.emptySet() : new HashSet<>(Arrays.asList(deptIds)));
        return u;
    }

    @Test
    void allScopeForManagementLikeRoleByConfigOnly() {
        LoginUser u = user(304L, 305L, DataScopes.ROLE_SCOPE_ALL);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("management")));
        ApplyScope scope = resolver.resolveFor(u);
        assertEquals(ApplyScope.SCOPE_ALL, scope.getScopeType());
    }

    @Test
    void projectManagerGetsDeptScopeFromConfig() {
        LoginUser u = user(8L, 101L, DataScopes.ROLE_SCOPE_DEPT, 101L);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("project_manager")));
        ApplyScope scope = resolver.resolveFor(u);
        assertEquals(ApplyScope.SCOPE_COLLEGE, scope.getScopeType());
        assertTrue(scope.getDeptIds().contains(101L));
    }

    @Test
    void memberGetsSelfScope() {
        LoginUser u = user(301L, 301L, DataScopes.ROLE_SCOPE_SELF);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("member")));
        ApplyScope scope = resolver.resolveFor(u);
        assertEquals(ApplyScope.SCOPE_SELF, scope.getScopeType());
    }

    @Test
    void customDeptScopeCarriesAllConfiguredDepts() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_CUSTOM, 102L, 306L);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("any_role")));
        ApplyScope scope = resolver.resolveFor(u);
        assertEquals(ApplyScope.SCOPE_COLLEGE, scope.getScopeType());
        assertTrue(scope.getDeptIds().containsAll(Arrays.asList(102L, 306L)));
    }

    @Test
    void detailReadableByDeptScopeEvenWithoutBusinessRoleKey() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_DEPT, 102L);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("custom_viewer")));
        ProjectApply apply = new ProjectApply();
        apply.setId("1");
        apply.setLeaderId(999L);
        apply.setCollegeId(102L);
        assertDoesNotThrow(() -> resolver.checkReadable(apply, u));
    }

    @Test
    void detailNotReadableOutsideDeptScope() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_DEPT, 102L);
        when(approverResolver.rolesOf(u)).thenReturn(new HashSet<>(Collections.singletonList("custom_viewer")));
        when(nodeMapper.selectCount(any())).thenReturn(0L);
        ProjectApply apply = new ProjectApply();
        apply.setId("1");
        apply.setLeaderId(999L);
        apply.setCollegeId(103L);
        assertThrows(ServiceException.class, () -> resolver.checkReadable(apply, u));
    }

    @Test
    void applicantAndHistoricalApproverAlwaysReadable() {
        LoginUser applicant = user(301L, 301L, DataScopes.ROLE_SCOPE_SELF);
        ProjectApply apply = new ProjectApply();
        apply.setId("2");
        apply.setLeaderId(301L);
        apply.setCollegeId(301L);
        assertDoesNotThrow(() -> resolver.checkReadable(apply, applicant));

        LoginUser approver = user(302L, 304L, DataScopes.ROLE_SCOPE_SELF);
        when(approverResolver.rolesOf(approver)).thenReturn(new HashSet<>(Collections.singletonList("member")));
        when(nodeMapper.selectCount(any())).thenReturn(1L);
        assertDoesNotThrow(() -> resolver.checkReadable(apply, approver));
    }
}