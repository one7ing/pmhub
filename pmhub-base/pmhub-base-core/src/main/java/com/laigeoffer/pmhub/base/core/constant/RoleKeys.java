package com.laigeoffer.pmhub.base.core.constant;

/**
 * 业务角色标识，对应 sys_role.role_key。
 * <p>
 * 放在 base-core 而不是各业务模块里，是因为同一批角色要被多个服务同时判断：
 * workflow 用它决定"这单该谁审"，project 用它决定"这个人能看哪些项目"。
 * 两边各写一份字符串，改一个 role_key 就得全项目搜引号，早晚漏一处，
 * 漏掉的那处不会报错，只会让某个角色看到不该看的数据。
 * <p>
 * 命名与 sys_role.role_name 对齐（2026-12-17 由历史教育场景的
 * counselor / college_leader / school_leader / student 迁移而来，
 * 迁移脚本：sql/2026-12-17-align-role-keys.sql）。
 *
 * @author pmhub
 */
public final class RoleKeys {

    private RoleKeys() {
    }

    /** 项目成员：参与具体项目的普通用户，项目数据默认只能看自己负责或参与的 */
    public static final String MEMBER = "member";

    /** 项目经理：项目级负责人；项目汇总按本人负责/参与范围，审批侧仍为初审角色 */
    public static final String PROJECT_MANAGER = "project_manager";

    /** 部门负责人：本部门数据范围，审批侧为中间审批级 */
    public static final String DEPT_LEADER = "dept_leader";

    /** 管理层：全局数据范围，审批侧为终审级 */
    public static final String MANAGEMENT = "management";

    /**
     * 超级管理员。
     * <p>
     * 不参与审批，但要看得到全部业务数据（运维排查、数据核对、给客户演示）。
     * 注意它和数据范围是两回事：admin 有查看权，没有审批权——
     * 审批权取决于当前节点上的 approver_id 是不是他。
     */
    public static final String ADMIN = "admin";
}
