package com.laigeoffer.pmhub.base.core.constant;

/**
 * 业务数据范围。
 * <p>
 * 全系统只有三种范围，申报列表（workflow）和项目台账（project）必须用同一套：
 * <ul>
 *   <li>{@link #ALL} —— 全校：管理员、学校领导</li>
 *   <li>{@link #COLLEGE} —— 本院：学院领导、辅导员</li>
 *   <li>{@link #SELF} —— 自己的：学生及其他角色</li>
 * </ul>
 * 两个服务各算一套的后果是"同一个账号在两个页面看到的条数不一样"，
 * 这属于一眼就能被看穿的缺陷，所以常量收在这里，判定逻辑各写一份但口径只有一份。
 *
 * @author pmhub
 */
public final class DataScopes {

    private DataScopes() {
    }

    /** 全校 */
    public static final String ALL = "ALL";

    /** 本院 */
    public static final String COLLEGE = "COLLEGE";

    /** 自己的 */
    public static final String SELF = "SELF";

    /** 角色数据范围配置：全部数据 */
    public static final String ROLE_SCOPE_ALL = "1";

    /** 角色数据范围配置：自定义部门数据 */
    public static final String ROLE_SCOPE_CUSTOM = "2";

    /** 角色数据范围配置：本部门数据 */
    public static final String ROLE_SCOPE_DEPT = "3";

    /** 角色数据范围配置：本部门及以下数据 */
    public static final String ROLE_SCOPE_DEPT_AND_CHILD = "4";

    /** 角色数据范围配置：仅本人数据 */
    public static final String ROLE_SCOPE_SELF = "5";
}
