package com.laigeoffer.pmhub.project.service;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 项目数据范围解析测试：只依据登录态下发的 dataScope/scopeDeptIds，不依赖具体业务角色。
 */
class ProjectScopeResolverTest {

    private final ProjectScopeResolver resolver = new ProjectScopeResolver();

    private LoginUser user(Long userId, Long deptId, String dataScope, Long... deptIds) {
        LoginUser u = new LoginUser();
        u.setUserId(userId);
        u.setDeptId(deptId);
        u.setDataScope(dataScope);
        u.setScopeDeptIds(deptIds == null ? Collections.emptySet() : new HashSet<>(Arrays.asList(deptIds)));
        return u;
    }

    @Test
    void superAdminAlwaysAllData() {
        LoginUser admin = user(1L, 101L, DataScopes.ROLE_SCOPE_SELF, 101L);
        admin.setRoles(new HashSet<>(Collections.singletonList("admin")));
        ProjectScope scope = resolver.resolveFor(admin);
        assertTrue(scope.isAll());
    }

    @Test
    void roleDataScopeAllMapsToAllWithoutBusinessRole() {
        // 没有 management 角色，只靠系统管理服务下发的 dataScope=1 就得到全部数据
        LoginUser u = user(309L, 101L, DataScopes.ROLE_SCOPE_ALL);
        u.setRoles(new HashSet<>(Collections.singletonList("custom_role")));
        ProjectScope scope = resolver.resolveFor(u);
        assertTrue(scope.isAll());
    }

    @Test
    void customDeptScopeUsesScopeDeptIds() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_CUSTOM, 102L, 306L);
        ProjectScope scope = resolver.resolveFor(u);
        assertTrue(scope.isCollege());
        assertTrue(scope.coversCollege(102L));
        assertTrue(scope.coversCollege(306L));
        assertFalse(scope.coversCollege(105L));
    }

    @Test
    void deptScopeOnlyCoversOwnDept() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_DEPT, 102L);
        ProjectScope scope = resolver.resolveFor(u);
        assertTrue(scope.isCollege());
        assertTrue(scope.coversCollege(102L));
        assertFalse(scope.coversCollege(306L));
    }

    @Test
    void deptAndChildScopeCoversChildren() {
        LoginUser u = user(310L, 102L, DataScopes.ROLE_SCOPE_DEPT_AND_CHILD, 102L, 306L);
        ProjectScope scope = resolver.resolveFor(u);
        assertTrue(scope.isCollege());
        assertTrue(scope.coversCollege(102L));
        assertTrue(scope.coversCollege(306L));
        assertFalse(scope.coversCollege(103L));
    }

    @Test
    void selfScopeOrMissingScopeFallsBackToSelf() {
        LoginUser self = user(301L, 301L, DataScopes.ROLE_SCOPE_SELF);
        assertTrue(resolver.resolveFor(self).isSelf());

        LoginUser unknown = user(301L, 301L, null);
        assertTrue(resolver.resolveFor(unknown).isSelf());
    }

    @Test
    void nullLoginUserFallsBackToSelf() {
        ProjectScope scope = resolver.resolveFor(null);
        assertTrue(scope.isSelf());
        assertEquals(null, scope.getUserId());
    }
}