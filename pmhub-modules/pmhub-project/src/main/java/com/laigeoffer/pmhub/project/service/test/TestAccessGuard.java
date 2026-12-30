package com.laigeoffer.pmhub.project.service.test;

import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.TcLibrary;
import com.laigeoffer.pmhub.project.domain.TcLibraryPermission;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.TcPlanPermission;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.mapper.TcLibraryPermissionMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanPermissionMapper;
import com.laigeoffer.pmhub.project.service.ProjectAccessGuard;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 测试管理权限判断：用例库按授权对象（角色/成员）判定，计划与报告沿用项目权限再叠加计划授权。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class TestAccessGuard {

    private final ProjectAccessGuard projectAccessGuard;
    private final TcLibraryPermissionMapper libraryPermissionMapper;
    private final TcPlanPermissionMapper planPermissionMapper;

    public Long currentUserId() {
        return SecurityUtils.getUserId();
    }

    public String currentUsername() {
        return SecurityUtils.getUsername();
    }

    /**
     * 当前登录人展示名：优先昵称，其次登录名。
     */
    public String displayName() {
        LoginUser user = SecurityUtils.getLoginUser();
        if (user == null) {
            return currentUsername();
        }
        if (user.getUser() != null && user.getUser().getNickName() != null && !user.getUser().getNickName().isBlank()) {
            return user.getUser().getNickName();
        }
        if (user.getNickName() != null && !user.getNickName().isBlank()) {
            return user.getNickName();
        }
        return user.getUsername() == null ? currentUsername() : user.getUsername();
    }

    public boolean isAdmin() {
        Long userId = currentUserId();
        if (SecurityUtils.isAdmin(userId)) {
            return true;
        }
        LoginUser user = SecurityUtils.getLoginUser();
        Set<String> roles = user == null || user.getRoles() == null ? Collections.emptySet() : user.getRoles();
        return roles.contains("admin") || roles.contains("superadmin");
    }

    public Set<String> currentRoles() {
        LoginUser user = SecurityUtils.getLoginUser();
        return user == null || user.getRoles() == null ? Collections.emptySet() : user.getRoles();
    }

    /**
     * 用例库权限校验：管理员与创建人拥有全部权限；VIEW 默认所有登录用户可看；
     * 其余权限查 tc_library_permission 的 ROLE / USER 授权。
     */
    public void assertLibraryPerm(TcLibrary library, String permCode) {
        if (library == null || library.getDeleted() != null && library.getDeleted() == 1) {
            throw new ServiceException("用例库不存在或已删除");
        }
        if (isAdmin() || currentUsername().equals(library.getCreatedBy())) {
            return;
        }
        if (TestConstants.PERM_VIEW.equals(permCode)) {
            return;
        }
        if (!hasLibraryPerm(library.getId(), permCode)) {
            throw new ServiceException("没有该用例库的" + permName(permCode) + "权限，请联系用例库创建人或管理员授权");
        }
    }

    public boolean hasLibraryPerm(String libraryId, String permCode) {
        List<TcLibraryPermission> rows = libraryPermissionMapper.selectList(
                new LambdaQueryWrapper<TcLibraryPermission>()
                        .eq(TcLibraryPermission::getLibraryId, libraryId)
                        .eq(TcLibraryPermission::getPermCode, permCode));
        if (rows == null || rows.isEmpty()) {
            return false;
        }
        Long userId = currentUserId();
        Set<String> roles = currentRoles();
        for (TcLibraryPermission row : rows) {
            if (TestConstants.SUBJECT_ROLE.equals(row.getSubjectType()) && roles.contains(row.getSubjectId())) {
                return true;
            }
            if (TestConstants.SUBJECT_USER.equals(row.getSubjectType())
                    && String.valueOf(userId).equals(row.getSubjectId())) {
                return true;
            }
        }
        return false;
    }

    public static String permName(String permCode) {
        switch (permCode == null ? "" : permCode) {
            case TestConstants.PERM_VIEW:
                return "查看";
            case TestConstants.PERM_CREATE:
                return "创建用例";
            case TestConstants.PERM_EDIT:
                return "编辑用例";
            case TestConstants.PERM_DELETE:
                return "删除用例";
            case TestConstants.PERM_MANAGE_MODULE:
                return "管理功能模块";
            default:
                return "操作";
        }
    }

    // ---------------------------- 测试计划 ----------------------------

    public boolean isPlanOwner(TcPlan plan) {
        if (plan == null) {
            return false;
        }
        Long userId = currentUserId();
        if (userId == null) {
            return false;
        }
        if (userId.equals(plan.getOwnerId())) {
            return true;
        }
        if (plan.getOwnerIds() != null && !plan.getOwnerIds().isBlank()) {
            return plan.getOwnerIds().contains("\"" + userId + "\"");
        }
        return false;
    }

    public boolean hasPlanPermission(String planId) {
        List<TcPlanPermission> rows = planPermissionMapper.selectList(
                new LambdaQueryWrapper<TcPlanPermission>().eq(TcPlanPermission::getPlanId, planId));
        if (rows == null || rows.isEmpty()) {
            return false;
        }
        Long userId = currentUserId();
        Set<String> roles = currentRoles();
        for (TcPlanPermission row : rows) {
            if (TestConstants.SUBJECT_ROLE.equals(row.getSubjectType()) && roles.contains(row.getSubjectId())) {
                return true;
            }
            if (TestConstants.SUBJECT_USER.equals(row.getSubjectType())
                    && String.valueOf(userId).equals(row.getSubjectId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 计划查看权限：管理员 / 计划负责人 / 计划授权 / 项目成员（可查看项目）。
     */
    public boolean canViewPlan(TcPlan plan) {
        if (plan == null) {
            return false;
        }
        if (isAdmin() || isPlanOwner(plan) || hasPlanPermission(plan.getId())) {
            return true;
        }
        try {
            Project project = projectAccessGuard.requireProject(plan.getProjectId());
            ProjectScope scope = projectAccessGuard.scope();
            return projectAccessGuard.canView(project, scope) || projectAccessGuard.canEdit(project, scope);
        } catch (Exception e) {
            return false;
        }
    }

    public void assertPlanViewable(TcPlan plan) {
        if (!canViewPlan(plan)) {
            throw new ServiceException("无权查看该测试计划");
        }
    }

    /**
     * 计划编辑权限：管理员 / 计划负责人 / 计划授权 / 项目可编辑成员。
     */
    public void assertPlanEditable(TcPlan plan) {
        if (plan == null) {
            throw new ServiceException("测试计划不存在");
        }
        if (isAdmin() || isPlanOwner(plan) || hasPlanPermission(plan.getId())) {
            return;
        }
        try {
            Project project = projectAccessGuard.requireProject(plan.getProjectId());
            ProjectScope scope = projectAccessGuard.scope();
            if (projectAccessGuard.canEdit(project, scope)) {
                return;
            }
        } catch (Exception e) {
            // 项目不存在时按无权限处理
        }
        throw new ServiceException("无权编辑该测试计划");
    }

    // ---------------------------- 测试报告 ----------------------------

    public boolean canViewProject(String projectId) {
        if (isAdmin()) {
            return true;
        }
        try {
            Project project = projectAccessGuard.requireProject(projectId);
            ProjectScope scope = projectAccessGuard.scope();
            return projectAccessGuard.canView(project, scope) || projectAccessGuard.canEdit(project, scope);
        } catch (Exception e) {
            return false;
        }
    }

    public void assertReportViewable(TcReport report) {
        if (report == null || report.getDeleted() != null && report.getDeleted() == 1) {
            throw new ServiceException("测试报告不存在或已删除");
        }
        if (!canViewProject(report.getProjectId())
                && !currentUsername().equals(report.getCreatedBy())) {
            throw new ServiceException("无权查看该测试报告");
        }
    }

    public void assertReportEditable(TcReport report) {
        if (report == null || report.getDeleted() != null && report.getDeleted() == 1) {
            throw new ServiceException("测试报告不存在或已删除");
        }
        if (isAdmin() || currentUsername().equals(report.getCreatedBy())) {
            return;
        }
        try {
            Project project = projectAccessGuard.requireProject(report.getProjectId());
            ProjectScope scope = projectAccessGuard.scope();
            if (projectAccessGuard.canEdit(project, scope)) {
                return;
            }
        } catch (Exception e) {
            // 项目不存在时按无权限处理
        }
        throw new ServiceException("无权修改该测试报告");
    }
}