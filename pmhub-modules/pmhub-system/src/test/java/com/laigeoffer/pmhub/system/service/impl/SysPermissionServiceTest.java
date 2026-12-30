package com.laigeoffer.pmhub.system.service.impl;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDept;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.system.domain.dto.UserDataScope;
import com.laigeoffer.pmhub.system.mapper.SysDeptMapper;
import com.laigeoffer.pmhub.system.mapper.SysRoleDeptMapper;
import com.laigeoffer.pmhub.system.service.ISysMenuService;
import com.laigeoffer.pmhub.system.service.ISysRoleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 数据范围计算测试：由角色 data_scope 配置驱动，多角色取最大范围。
 */
@ExtendWith(MockitoExtension.class)
class SysPermissionServiceTest {

    @Mock
    private ISysRoleService roleService;

    @Mock
    private ISysMenuService menuService;

    @Mock
    private SysRoleDeptMapper roleDeptMapper;

    @Mock
    private SysDeptMapper deptMapper;

    @InjectMocks
    private SysPermissionService service;

    private SysUser user(Long userId, Long deptId) {
        SysUser u = new SysUser();
        u.setUserId(userId);
        u.setDeptId(deptId);
        return u;
    }

    private SysRole role(Long roleId, String roleKey, String dataScope, String status) {
        SysRole r = new SysRole(roleId);
        r.setRoleKey(roleKey);
        r.setDataScope(dataScope);
        r.setStatus(status);
        r.setFlag(true);
        return r;
    }

    @Test
    void superAdminUserIdOneGetsAllData() {
        UserDataScope scope = service.resolveDataScope(user(1L, 101L));
        assertEquals(DataScopes.ROLE_SCOPE_ALL, scope.getDataScope());
        verifyNoInteractions(roleService, roleDeptMapper, deptMapper);
    }

    @Test
    void adminRoleGetsAllDataRegardlessOfConfiguredScope() {
        SysUser u = user(9L, 101L);
        when(roleService.selectRolesByUserId(9L))
                .thenReturn(Collections.singletonList(role(1L, "admin", "5", "0")));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_ALL, scope.getDataScope());
    }

    @Test
    void customScopeAggregatesRoleDepts() {
        SysUser u = user(9L, 101L);
        SysRole r1 = role(115L, "project_manager", "2", "0");
        SysRole r2 = role(116L, "dept_leader", "2", "0");
        when(roleService.selectRolesByUserId(9L)).thenReturn(Arrays.asList(r1, r2));
        when(roleDeptMapper.selectDeptIdsByRoleId(115L)).thenReturn(Arrays.asList(101L, 102L));
        when(roleDeptMapper.selectDeptIdsByRoleId(116L)).thenReturn(Collections.singletonList(306L));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_CUSTOM, scope.getDataScope());
        assertEquals(new HashSet<>(Arrays.asList(101L, 102L, 306L)), scope.getDeptIds());
    }

    @Test
    void deptScopeReturnsOwnDeptOnly() {
        SysUser u = user(8L, 101L);
        when(roleService.selectRolesByUserId(8L))
                .thenReturn(Collections.singletonList(role(115L, "project_manager", "3", "0")));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_DEPT, scope.getDataScope());
        assertEquals(new HashSet<>(Collections.singletonList(101L)), scope.getDeptIds());
        verifyNoInteractions(deptMapper);
    }

    @Test
    void deptAndChildScopeIncludesDescendants() {
        SysUser u = user(310L, 102L);
        SysDept child = new SysDept();
        child.setDeptId(306L);
        when(roleService.selectRolesByUserId(310L))
                .thenReturn(Collections.singletonList(role(117L, "management", "4", "0")));
        when(deptMapper.selectChildrenDeptById(102L)).thenReturn(Collections.singletonList(child));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_DEPT_AND_CHILD, scope.getDataScope());
        assertEquals(new HashSet<>(Arrays.asList(102L, 306L)), scope.getDeptIds());
    }

    @Test
    void multiRoleTakesWidestScope() {
        SysUser u = user(8L, 101L);
        SysRole self = role(118L, "member", "5", "0");
        SysRole dept = role(115L, "project_manager", "3", "0");
        SysRole all = role(117L, "management", "1", "0");
        when(roleService.selectRolesByUserId(8L)).thenReturn(Arrays.asList(self, dept, all));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_ALL, scope.getDataScope());
        assertTrue(scope.getDeptIds().isEmpty());
    }

    @Test
    void deptLeaderPlusQaAdminTakesDeptAndChildWiderThanDept() {
        SysUser u = user(302L, 304L);
        SysRole deptLeader = role(116L, "dept_leader", "4", "0");
        SysRole qaAdmin = role(122L, "qa_admin", "3", "0");
        SysDept child = new SysDept();
        child.setDeptId(401L);
        when(roleService.selectRolesByUserId(302L)).thenReturn(Arrays.asList(deptLeader, qaAdmin));
        when(deptMapper.selectChildrenDeptById(304L)).thenReturn(Collections.singletonList(child));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_DEPT_AND_CHILD, scope.getDataScope());
        assertEquals(new HashSet<>(Arrays.asList(304L, 401L)), scope.getDeptIds());
    }

    @Test
    void disabledRoleAndInvalidScopeFallBackToSelf() {
        SysUser u = user(301L, 301L);
        SysRole disabledAll = role(117L, "management", "1", "1");
        SysRole invalid = role(115L, "project_manager", "9", "0");
        when(roleService.selectRolesByUserId(301L)).thenReturn(Arrays.asList(disabledAll, invalid));
        UserDataScope scope = service.resolveDataScope(u);
        assertEquals(DataScopes.ROLE_SCOPE_SELF, scope.getDataScope());
        assertTrue(scope.getDeptIds().isEmpty());
    }

    @Test
    void emptyRolesOrNullUserReturnsSelfScope() {
        assertEquals(DataScopes.ROLE_SCOPE_SELF, service.resolveDataScope(null).getDataScope());
        SysUser u = user(301L, 301L);
        when(roleService.selectRolesByUserId(301L)).thenReturn(Collections.emptyList());
        assertEquals(DataScopes.ROLE_SCOPE_SELF, service.resolveDataScope(u).getDataScope());
    }
}