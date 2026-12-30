package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.Set;

/**
 * 列表数据范围。
 * <p>
 * 由后端根据当前登录人的角色数据范围（sys_role.data_scope）算出来，不接受前端传参。
 * 三种范围：
 * 仅本人 —— 只能看自己提的（SELF）
 * 自定义部门 / 本部门 / 本部门及以下 —— 看生效部门集合内的申报（COLLEGE）
 * 全部数据 —— 看全部（ALL）
 *
 * @author pmhub
 */
@Data
public class ApplyScope implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 全部 */
    public static final String SCOPE_ALL = DataScopes.ALL;

    /** 只看自己提的 */
    public static final String SCOPE_SELF = DataScopes.SELF;

    /** 看指定部门集合 */
    public static final String SCOPE_COLLEGE = DataScopes.COLLEGE;

    private String scopeType;

    /** SELF 时用：当前登录人 */
    private Long userId;

    /** 当前登录人所在部门，兼容旧逻辑与日志排查 */
    private Long collegeId;

    /** COLLEGE 时用：生效部门集合（自定义部门/本部门/本部门及以下） */
    private Set<Long> deptIds = Collections.emptySet();
}