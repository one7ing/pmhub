package com.laigeoffer.pmhub.system.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.constant.RoleKeys;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDept;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.system.domain.dto.UserDataScope;
import com.laigeoffer.pmhub.system.mapper.SysDeptMapper;
import com.laigeoffer.pmhub.system.mapper.SysRoleDeptMapper;
import com.laigeoffer.pmhub.system.service.ISysMenuService;
import com.laigeoffer.pmhub.system.service.ISysPermissionService;
import com.laigeoffer.pmhub.system.service.ISysRoleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户权限处理
 *
 * @author canghe
 */
@Component
public class SysPermissionService implements ISysPermissionService {
    @Autowired
    private ISysRoleService roleService;

    @Autowired
    private ISysMenuService menuService;

    @Autowired
    private SysRoleDeptMapper roleDeptMapper;

    @Autowired
    private SysDeptMapper deptMapper;

    /**
     * 获取角色数据权限
     *
     * @param user 用户信息
     * @return 角色权限信息
     */
    public Set<String> getRolePermission(SysUser user) {
        Set<String> roles = new HashSet<String>();
        // 管理员拥有所有权限
        if (user.isAdmin()) {
            roles.add(RoleKeys.ADMIN);
        } else {
            roles.addAll(roleService.selectRolePermissionByUserId(user.getUserId()));
        }
        return roles;
    }

    /**
     * 获取菜单数据权限
     *
     * @param user 用户信息
     * @return 菜单权限信息
     */
    public Set<String> getMenuPermission(SysUser user) {
        Set<String> perms = new HashSet<String>();
        // 管理员拥有所有权限
        if (user.isAdmin()) {
            perms.add("*:*:*");
        } else {
            List<SysRole> roles = user.getRoles();
            if (ObjectUtil.isNotEmpty(roles) && roles.size() > 1) {
                // 多角色设置permissions属性，以便数据权限匹配权限
                for (SysRole role : roles) {
                    Set<String> rolePerms = menuService.selectMenuPermsByRoleId(role.getRoleId());
                    role.setPermissions(rolePerms);
                    perms.addAll(rolePerms);
                }
            } else {
                perms.addAll(menuService.selectMenuPermsByUserId(user.getUserId()));
            }
        }
        return perms;
    }

    /**
     * 计算用户生效的数据范围。
     * <p>
     * 规则：超管（user_id=1 或 admin 角色）直接全部数据；其余按已启用角色的
     * sys_role.data_scope 合并取最大范围：任一角色为全部数据则全部数据，
     * 否则把自定义部门、本部门、本部门及以下的部门集合求并集（3 本部门比
     * 4 本部门及以下窄，不能简单按数字大小比较），都为仅本人时只返回仅本人。
     *
     * @param user 用户信息
     * @return 生效的数据范围
     */
    @Override
    public UserDataScope resolveDataScope(SysUser user) {
        // 没有用户或用户编号时按最小权限处理，避免空指针
        if (user == null || user.getUserId() == null) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_SELF, Collections.emptySet());
        }
        // 超管（含 user_id=1 兜底）永远拥有全部数据
        if (user.isAdmin()) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_ALL, Collections.emptySet());
        }
        // 查询用户启用状态的角色（含 data_scope 配置）
        List<SysRole> roles = roleService.selectRolesByUserId(user.getUserId());
        if (ObjectUtil.isEmpty(roles)) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_SELF, Collections.emptySet());
        }
        // 标记是否存在“全部数据”类角色，命中即直接返回全部范围
        boolean hasAllScope = false;
        // 标记是否存在“本部门及以下”类角色，用于决定最终范围标签
        boolean hasDeptAndChildScope = false;
        // 标记是否存在“自定义部门”类角色，用于决定最终范围标签
        boolean hasCustomScope = false;
        // 标记是否存在“本部门”类角色，用于决定最终范围标签
        boolean hasDeptScope = false;
        // 汇总多角色合并后的有效部门集合
        Set<Long> deptIds = new HashSet<>();
        // 逐个角色合并数据范围：忽略停用角色，admin 角色直接提升为全部数据
        for (SysRole role : roles) {
            // 只统计分配给当前用户且已启用的角色
            if (role == null || !role.isFlag() || !"0".equals(role.getStatus())) {
                continue;
            }
            // admin 角色不依赖 data_scope 配置，直接返回全部数据
            if (RoleKeys.ADMIN.equals(role.getRoleKey())) {
                return UserDataScope.of(DataScopes.ROLE_SCOPE_ALL, Collections.emptySet());
            }
            // 非法或缺省的数据范围按“仅本人”处理
            String dataScope = normalizeRoleDataScope(role.getDataScope());
            // 任一角色拥有全部数据权限时，最终范围即为全部数据
            if (DataScopes.ROLE_SCOPE_ALL.equals(dataScope)) {
                hasAllScope = true;
                continue;
            }
            // 自定义部门：并入角色在 sys_role_dept 中配置的部门集合
            if (DataScopes.ROLE_SCOPE_CUSTOM.equals(dataScope)) {
                hasCustomScope = true;
                List<Long> customDeptIds = roleDeptMapper.selectDeptIdsByRoleId(role.getRoleId());
                if (customDeptIds != null) {
                    deptIds.addAll(customDeptIds);
                }
                continue;
            }
            // 本部门：并入用户所在部门
            if (DataScopes.ROLE_SCOPE_DEPT.equals(dataScope)) {
                hasDeptScope = true;
                if (user.getDeptId() != null) {
                    deptIds.add(user.getDeptId());
                }
                continue;
            }
            // 本部门及以下：并入用户所在部门及其全部子孙部门
            if (DataScopes.ROLE_SCOPE_DEPT_AND_CHILD.equals(dataScope)) {
                hasDeptAndChildScope = true;
                if (user.getDeptId() != null) {
                    deptIds.add(user.getDeptId());
                    List<SysDept> children = deptMapper.selectChildrenDeptById(user.getDeptId());
                    if (children != null) {
                        for (SysDept child : children) {
                            if (child != null && child.getDeptId() != null) {
                                deptIds.add(child.getDeptId());
                            }
                        }
                    }
                }
                continue;
            }
            // 其余情况为仅本人，不并入任何部门
        }
        // 任一启用角色为全部数据时直接返回全部范围
        if (hasAllScope) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_ALL, Collections.emptySet());
        }
        // 所有角色都只有仅本人，或本部门类角色但用户无部门时，按仅本人处理
        if (deptIds.isEmpty()) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_SELF, Collections.emptySet());
        }
        // 存在本部门及以下角色时标签取 4，部门集合已包含其下级
        if (hasDeptAndChildScope) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_DEPT_AND_CHILD, deptIds);
        }
        // 存在自定义部门角色时标签取 2
        if (hasCustomScope) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_CUSTOM, deptIds);
        }
        // 仅剩本部门角色时标签取 3
        if (hasDeptScope) {
            return UserDataScope.of(DataScopes.ROLE_SCOPE_DEPT, deptIds);
        }
        // 兜底返回仅本人
        return UserDataScope.of(DataScopes.ROLE_SCOPE_SELF, Collections.emptySet());
    }

    /**
     * 规范化角色的数据范围配置，非 1-5 的值按仅本人处理。
     *
     * @param dataScope 原始配置
     * @return 规范化后的数据范围
     */
    private String normalizeRoleDataScope(String dataScope) {
        // 只接受标准五档取值，其他一律降级为仅本人
        if (DataScopes.ROLE_SCOPE_ALL.equals(dataScope)
                || DataScopes.ROLE_SCOPE_CUSTOM.equals(dataScope)
                || DataScopes.ROLE_SCOPE_DEPT.equals(dataScope)
                || DataScopes.ROLE_SCOPE_DEPT_AND_CHILD.equals(dataScope)
                || DataScopes.ROLE_SCOPE_SELF.equals(dataScope)) {
            return dataScope;
        }
        return DataScopes.ROLE_SCOPE_SELF;
    }
}