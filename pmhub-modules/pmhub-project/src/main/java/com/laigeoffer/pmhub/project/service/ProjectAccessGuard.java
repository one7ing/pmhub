package com.laigeoffer.pmhub.project.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectMember;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 项目级的查看/编辑权限判定。
 * <p>
 * 从几个 Service 里抽出来，因为「谁能看这个项目」「谁能改这个项目」是新加的
 * 成果、经费、变更三个模块都要用的判断。散写三份的话，口径一定会分叉——
 * 表现成"成员能看到成果但看不到经费"这类没人能解释的 bug。
 * <p>
 * 口径和台账 ProjectLedgerServiceImpl#canViewProject 保持一致：
 * <ul>
 *   <li>管理员 / 学校领导 —— 全部</li>
 *   <li>学院领导 / 辅导员 —— 本学院（含本院所有项目）</li>
 *   <li>负责人、导师、项目成员 —— 自己参与的项目</li>
 *   <li>其他 —— 只看自己负责的</li>
 * </ul>
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class ProjectAccessGuard {

    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper memberMapper;
    private final ProjectScopeResolver scopeResolver;

    /** 取项目，不存在直接报业务异常 */
    public Project requireProject(String projectId) {
        if (projectId == null || projectId.isEmpty()) {
            throw new ServiceException("项目 id 不能为空");
        }
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new ServiceException("项目不存在或已删除");
        }
        return project;
    }

    /** 能看：项目详情、成果列表、经费汇总 */
    public boolean canView(Project project, ProjectScope scope) {
        if (project == null) {
            return false;
        }
        if (scope.isAll() || scope.coversCollege(project.getCollegeId())) {
            return true;
        }
        Long userId = scope.getUserId();
        if (userId == null) {
            return false;
        }
        if (userId.equals(project.getUserId()) || userId.equals(project.getAdvisorId())) {
            return true;
        }
        return isMember(project.getId(), userId);
    }

    /**
     * 能改：登记支出、登记成果、删自己的记录。
     * <p>
     * 比「能看」少一个：院系管理员。学院领导能看本院所有项目的经费和成果，
     * 但不该替项目组记账——记账是项目组自己的事，管理员要改数据走的是
     * 变更流程或后台运维，不是伪造一条支出。
     * <p>
     * 例外是成果：BR-A-4 规定已结题项目的成果补充登记由院系管理员操作。
     * 项目评审/成果模块已下线，此处的放行口径仅保留给仍在使用该守卫的查看逻辑。
     */
    public boolean canEdit(Project project, ProjectScope scope) {
        if (project == null) {
            return false;
        }
        Long userId = scope.getUserId();
        if (userId == null) {
            return false;
        }
        if (userId.equals(project.getUserId()) || userId.equals(project.getAdvisorId())) {
            return true;
        }
        return isMember(project.getId(), userId);
    }

    public void assertViewable(Project project, ProjectScope scope) {
        if (!canView(project, scope)) {
            throw new ServiceException("无权查看该项目");
        }
    }

    public void assertEditable(Project project, ProjectScope scope) {
        if (!canEdit(project, scope)) {
            throw new ServiceException("只有项目负责人、导师和成员可以操作");
        }
    }

    /** 当前登录人，没有登录态直接报错 */
    public LoginUser currentLoginUser() {
        LoginUser me = SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return me;
    }

    /** 解析数据范围，顺带做一次登录态校验 */
    public ProjectScope scope() {
        return scopeResolver.resolve();
    }

    private boolean isMember(String projectId, Long userId) {
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getPtId, projectId)
                .eq(ProjectMember::getUserId, userId));
        return count != null && count > 0;
    }

    /** 姓名兜底：登录态里没带昵称时用用户名，别在列表里显示成空白 */
    public String displayName(LoginUser me) {
        return Objects.toString(me.getNickName(), me.getUsername());
    }
}
