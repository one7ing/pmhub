package com.laigeoffer.pmhub.workflow.apply.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.constant.RoleKeys;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyScope;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.resolver.ApproverResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 申报侧的数据范围与查看权限。
 * <p>
 * 从 ApplyServiceImpl 里拆出来，是因为"谁能看哪些单子"和"单子怎么流转"是两件事：
 * 前者被列表、详情、盯办、首页统计四处复用，后者只在审批动作里用。
 * 混在一个 800 多行的类里，改权限要翻半天才能确认有没有漏改。
 * <p>
 * 数据范围由系统管理服务按 sys_role.data_scope 计算后随登录态下发，
 * 这里不再按具体业务 role_key 分支判断：
 * <ul>
 *   <li>数据范围 1（全部数据）→ ALL：全部申报单</li>
 *   <li>数据范围 2/3/4（自定义部门/本部门/本部门及以下）→ COLLEGE：生效部门集合内的申报单</li>
 *   <li>数据范围 5（仅本人）→ SELF：自己提交的</li>
 * </ul>
 * 仅保留超级管理员（admin / user_id=1）兜底为全部数据。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplyScopeResolver {

    private final ApproverResolver approverResolver;
    private final ApprovalNodeMapper nodeMapper;

    /**
     * 算列表数据范围。
     * <p>
     * 注意：这个范围是后端算的，接口不接收前端传的 collegeId/leaderId，
     * 不然改个参数就能看别人的单子。
     */
    public ApplyScope resolve() {
        return resolveFor(currentLoginUser());
    }

    /**
     * 按指定登录态计算数据范围（便于单元测试直接构造登录态验证）。
     *
     * @param me 登录态
     * @return 申报数据范围
     */
    ApplyScope resolveFor(LoginUser me) {
        Set<String> roles = approverResolver.rolesOf(me);

        ApplyScope scope = new ApplyScope();
        scope.setUserId(me.getUserId());
        scope.setCollegeId(me.getDeptId());
        // 超级管理员拥有全部申报数据
        if (isSuperAdmin(me, roles)) {
            scope.setScopeType(ApplyScope.SCOPE_ALL);
            return scope;
        }
        // 读取系统管理服务计算好的数据范围配置
        String roleDataScope = me.getDataScope();
        // 全部数据范围
        if (DataScopes.ROLE_SCOPE_ALL.equals(roleDataScope)) {
            scope.setScopeType(ApplyScope.SCOPE_ALL);
            return scope;
        }
        // 部门范围：自定义部门/本部门/本部门及以下
        if (DataScopes.ROLE_SCOPE_CUSTOM.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT_AND_CHILD.equals(roleDataScope)) {
            scope.setScopeType(ApplyScope.SCOPE_COLLEGE);
            // 复制一份部门集合，避免调用方修改登录态缓存
            Set<Long> deptIds = me.getScopeDeptIds() == null
                    ? Collections.emptySet() : new HashSet<>(me.getScopeDeptIds());
            scope.setDeptIds(deptIds);
            // 部门集合为空时日志留痕，列表会按部门条件过滤为空
            if (deptIds.isEmpty()) {
                log.warn("[数据范围] 用户 {} 的数据范围为 {} 但没有生效部门，申报数据将不可见",
                        scope.getUserId(), roleDataScope);
            }
            return scope;
        }
        // 仅本人及未识别的配置：只看自己提交的
        scope.setScopeType(ApplyScope.SCOPE_SELF);
        return scope;
    }

    /**
     * 是否超级管理员。
     * <p>
     * 除了看角色，还兜底认 user_id = 1：若依约定 admin 就是 1 号用户，
     * 历史上 sys_user_role 里缺 admin 的关联记录时，光看角色会算成「项目成员」，
     * 结果管理员进去一条数据都看不到。
     */
    public boolean isSuperAdmin(LoginUser me, Set<String> roles) {
        return (me.getUserId() != null && me.getUserId() == 1L)
                || (roles != null && roles.contains(RoleKeys.ADMIN));
    }

    /**
     * 详情页的查看权限。
     * <p>
     * 五种人能看：管理员、申请人本人、数据范围覆盖该部门的人、
     * 历史上审过这单的人。最后一条不能省：审批人被调整过之后，他仍然要能回看自己当时审的单子。
     */
    public void checkReadable(ProjectApply apply, LoginUser me) {
        // 申请人本人可查看
        if (Objects.equals(me.getUserId(), apply.getLeaderId())) {
            return;
        }
        Set<String> roles = approverResolver.rolesOf(me);
        // 超级管理员可查看任意申报单
        if (isSuperAdmin(me, roles)) {
            return;
        }
        // 登录态中的数据范围覆盖申报单所属部门时可查看
        if (coversDept(me, apply.getCollegeId())) {
            return;
        }
        Long handled = nodeMapper.selectCount(new LambdaQueryWrapper<ApprovalNode>()
                .eq(ApprovalNode::getApplyId, apply.getId())
                .eq(ApprovalNode::getApproverId, me.getUserId())
                .ne(ApprovalNode::getStatus, NodeHandleStatusEnum.SKIP.getCode()));
        // 历史审批人可回看自己经手的申报单
        if (handled != null && handled > 0) {
            return;
        }
        throw new ServiceException("无权查看该申报单");
    }

    /**
     * 申报单编辑、绑定附件、删除附件等写操作权限。
     * 审批人可以查看和审批，但不能替申请人维护申报材料。
     */
    public void checkEditable(ProjectApply apply, LoginUser me) {
        if (apply == null) {
            throw new ServiceException("申报单不存在");
        }
        if (me != null && Objects.equals(me.getUserId(), apply.getLeaderId())) {
            return;
        }
        Set<String> roles = approverResolver.rolesOf(me);
        if (isSuperAdmin(me, roles)) {
            return;
        }
        throw new ServiceException("无权维护该申报附件");
    }

    /**
     * 登录态中的数据范围是否覆盖指定部门。
     *
     * @param me       当前登录人
     * @param collegeId 数据所属部门
     * @return 是否覆盖
     */
    private boolean coversDept(LoginUser me, Long collegeId) {
        if (me == null) {
            return false;
        }
        // 全部数据范围覆盖任意部门
        if (DataScopes.ROLE_SCOPE_ALL.equals(me.getDataScope())) {
            return true;
        }
        // 部门范围要求数据部门落在登录态下发的部门集合内
        String roleDataScope = me.getDataScope();
        boolean deptScoped = DataScopes.ROLE_SCOPE_CUSTOM.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT.equals(roleDataScope)
                || DataScopes.ROLE_SCOPE_DEPT_AND_CHILD.equals(roleDataScope);
        return deptScoped && collegeId != null
                && me.getScopeDeptIds() != null && me.getScopeDeptIds().contains(collegeId);
    }

    /**
     * 取当前登录人。没有登录态直接报"登录已失效"，不返回 null 让调用方各自判断。
     */
    public LoginUser currentLoginUser() {
        LoginUser me = SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return me;
    }
}