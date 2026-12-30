package com.laigeoffer.pmhub.project.domain.dto;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.Set;

/**
 * 项目数据范围。
 * <p>
 * 由后端根据当前登录人的角色数据范围（sys_role.data_scope）算出来，
 * 接口不接收前端传的范围参数——否则改个 collegeId 就能看别人的项目。
 * <p>
 * 三种范围语义（见 {@link DataScopes}）：
 * 全部数据（范围 1）→ ALL；自定义部门/本部门/本部门及以下（范围 2/3/4）→ COLLEGE + deptIds；
 * 仅本人（范围 5）→ SELF。台账、我的项目、详情的查看与审核权限全部读这一份对象，
 * 不再各写一套 if。
 *
 * @author pmhub
 */
@Data
public class ProjectScope implements Serializable {

    private static final long serialVersionUID = 1L;

    /** ALL / COLLEGE / SELF */
    private String scopeType;

    /** 当前登录人，SELF 范围和"是否项目负责人/导师/成员"的判定都用它 */
    private Long userId;

    /** 当前登录人所在部门，兼容旧逻辑与日志排查 */
    private Long collegeId;

    /** COLLEGE 范围下生效的部门集合（自定义部门/本部门/本部门及以下） */
    private Set<Long> deptIds = Collections.emptySet();

    public boolean isAll() {
        return DataScopes.ALL.equals(scopeType);
    }

    public boolean isCollege() {
        return DataScopes.COLLEGE.equals(scopeType);
    }

    public boolean isSelf() {
        return DataScopes.SELF.equals(scopeType);
    }

    /**
     * 能不能审部门这一级的材料。
     * <p>
     * 全部数据范围对全部部门成立；部门范围只对集合内的部门成立。
     * 少了这个部门判断，A 部门的负责人能把 B 部门的结题材料点通过。
     */
    public boolean canAuditCollegeLevel(Long projectCollegeId) {
        return coversCollege(projectCollegeId);
    }

    /**
     * 这条数据是不是落在我的范围里（不算"我是负责人/成员"这层兜底）。
     */
    public boolean coversCollege(Long projectCollegeId) {
        // 全部数据范围覆盖任意部门
        if (isAll()) {
            return true;
        }
        // 部门范围要求项目部门落在生效部门集合内
        if (!isCollege() || projectCollegeId == null) {
            return false;
        }
        // 优先使用角色配置下发的部门集合
        if (deptIds != null && !deptIds.isEmpty()) {
            return deptIds.contains(projectCollegeId);
        }
        // 兜底兼容：集合为空时退回当前登录人所在部门
        return projectCollegeId.equals(collegeId);
    }
}