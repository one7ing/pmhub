package com.laigeoffer.pmhub.project.service;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.constant.RoleKeys;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 项目数据范围解析。
 * <p>
 * 项目在这个系统里同时挂在两条线上：申报立项产生的业务项目（pmhub_project）和
 * 开源协作模块的成员制项目。两条线各自判断"这个人能看哪些项目"容易算出两个答案，
 * 所以把判定收敛到这里，台账和我的项目共用同一套口径。
 * <p>
 * 数据范围完全由系统管理服务按 sys_role.data_scope 计算后随登录态下发，
 * 这里不再按具体业务 role_key 分支判断，新增或调整角色只需改系统管理里的角色配置：
 * <ul>
 *   <li>数据范围 1（全部数据）→ {@link DataScopes#ALL}</li>
 *   <li>数据范围 2/3/4（自定义部门/本部门/本部门及以下）→ {@link DataScopes#COLLEGE}，部门集合取登录态里的 scopeDeptIds</li>
 *   <li>数据范围 5（仅本人）→ {@link DataScopes#SELF}</li>
 * </ul>
 * 仅保留超级管理员（admin / user_id=1）兜底为全部数据。
 *
 * @author pmhub
 */
@Component
public class ProjectScopeResolver {

    private static final Logger log = LoggerFactory.getLogger(ProjectScopeResolver.class);

    /**
     * 算当前登录人的数据范围。
     */
    public ProjectScope resolve() {
        return resolveFor(currentLoginUser());
    }

    /**
     * 按指定登录态计算数据范围（便于单元测试直接构造登录态验证）。
     *
     * @param me 登录态，可为空
     * @return 项目数据范围
     */
    ProjectScope resolveFor(LoginUser me) {
        Set<String> roles = rolesOf(me);

        ProjectScope scope = new ProjectScope();
        scope.setUserId(me == null ? null : me.getUserId());
        scope.setCollegeId(me == null ? null : me.getDeptId());

        // 无登录态按最小权限处理
        if (me == null || me.getUserId() == null) {
            scope.setScopeType(DataScopes.SELF);
            return scope;
        }
        // 超级管理员拥有全部数据范围
        if (isSuperAdmin(scope.getUserId(), roles)) {
            scope.setScopeType(DataScopes.ALL);
            return scope;
        }
        // 读取系统管理服务计算好的数据范围配置
        String roleDataScope = me.getDataScope();
        // 全部数据：无需部门集合
        if (DataScopes.ROLE_SCOPE_ALL.equals(roleDataScope)) {
            scope.setScopeType(DataScopes.ALL);
            return scope;
        }
        // 自定义部门/本部门/本部门及以下：统一按部门集合过滤
        if (DataScopes.ROLE_SCOPE_CUSTOM.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT_AND_CHILD.equals(roleDataScope)) {
            scope.setScopeType(DataScopes.COLLEGE);
            // 复制一份部门集合，避免调用方修改登录态缓存
            Set<Long> deptIds = me.getScopeDeptIds() == null
                    ? Collections.emptySet() : new HashSet<>(me.getScopeDeptIds());
            scope.setDeptIds(deptIds);
            // 部门集合为空说明角色未配置对应部门，日志留痕便于排查
            if (deptIds.isEmpty()) {
                log.warn("[数据范围] 用户 {} 的数据范围为 {} 但没有生效部门，部门数据将不可见",
                        scope.getUserId(), roleDataScope);
            }
            return scope;
        }
        // 仅本人及未识别的配置：只看自己负责或参与的项目
        scope.setScopeType(DataScopes.SELF);
        return scope;
    }

    /**
     * 是否超级管理员，能看全部业务数据。
     * <p>
     * 除了 role_key=admin，还兜底认 user_id = 1：若依约定 admin 就是 1 号用户。
     * 库里 sys_user_role 一旦缺 admin 的关联记录，角色集合是空的，
     * 光看角色会把管理员降级成「只能看自己」，进去一条数据都没有。
     */
    public boolean isSuperAdmin(Long userId, Set<String> roles) {
        if (userId != null && userId == 1L) {
            return true;
        }
        return roles != null && roles.contains(RoleKeys.ADMIN);
    }

    private LoginUser currentLoginUser() {
        try {
            return SecurityUtils.getLoginUser();
        } catch (Exception e) {
            // 内部调用没有登录态时不应该炸，按最小权限处理
            return null;
        }
    }

    private Set<String> rolesOf(LoginUser me) {
        if (me == null || me.getRoles() == null) {
            return Collections.emptySet();
        }
        // LoginUser.roles 里已经是角色 key（member / project_manager / dept_leader ...），
        // 这里只用于识别超级管理员，业务角色不再参与数据范围判断
        return me.getRoles();
    }
}