package com.laigeoffer.pmhub.base.core.async;

/**
 * 异步任务业务类型常量（三服务统一口径）。
 *
 * @author pmhub
 */
public final class AsyncBizTypes {

    private AsyncBizTypes() {
    }

    /** 项目管理：项目列表导出 */
    public static final String PROJECT_EXPORT = "PROJECT_EXPORT";
    /** 项目任务：导出全部 */
    public static final String PROJECT_TASK_EXPORT_ALL = "TASK_EXPORT_ALL";
    /** 项目任务：导出选中 */
    public static final String PROJECT_TASK_EXPORT_SELECTED = "TASK_EXPORT_SELECTED";
    /** 项目任务：导入 */
    public static final String PROJECT_TASK_IMPORT = "TASK_IMPORT";
    /** 项目台账：导出 */
    public static final String PROJECT_LEDGER_EXPORT = "LEDGER_EXPORT";
    /** 测试管理：用例导出 */
    public static final String TEST_CASE_EXPORT = "TEST_CASE_EXPORT";
    /** 测试管理：用例导入 */
    public static final String TEST_CASE_IMPORT = "TEST_CASE_IMPORT";
    /** 测试管理：计划用例导出 */
    public static final String TEST_PLAN_CASE_EXPORT = "TEST_PLAN_CASE_EXPORT";
    /** 测试管理：测试报告导出 */
    public static final String TEST_REPORT_EXPORT = "TEST_REPORT_EXPORT";
    /** 申报审批：申报列表导出 */
    public static final String WORKFLOW_APPLY_EXPORT = "APPLY_EXPORT";
    /** 系统管理：8 类系统导出（阶段 3 接入执行器） */
    public static final String SYS_USER_EXPORT = "SYS_USER_EXPORT";
    public static final String SYS_ROLE_EXPORT = "SYS_ROLE_EXPORT";
    public static final String SYS_CONFIG_EXPORT = "SYS_CONFIG_EXPORT";
    public static final String SYS_DICT_TYPE_EXPORT = "SYS_DICT_TYPE_EXPORT";
    public static final String SYS_DICT_DATA_EXPORT = "SYS_DICT_DATA_EXPORT";
    public static final String SYS_POST_EXPORT = "SYS_POST_EXPORT";
    public static final String SYS_OPERLOG_EXPORT = "SYS_OPERLOG_EXPORT";
    public static final String SYS_LOGININFOR_EXPORT = "SYS_LOGININFOR_EXPORT";
}