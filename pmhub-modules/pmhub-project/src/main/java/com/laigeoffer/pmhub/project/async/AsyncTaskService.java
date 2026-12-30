package com.laigeoffer.pmhub.project.async;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;

import java.util.List;
import java.util.Map;

/**
 * 异步任务中心服务。
 *
 * @author pmhub
 */
public interface AsyncTaskService {

    String BIZ_PROJECT_EXPORT = "PROJECT_EXPORT";
    String BIZ_TASK_EXPORT_ALL = "TASK_EXPORT_ALL";
    String BIZ_TASK_EXPORT_SELECTED = "TASK_EXPORT_SELECTED";
    String BIZ_TASK_IMPORT = "TASK_IMPORT";
    String BIZ_LEDGER_EXPORT = "LEDGER_EXPORT";
    String BIZ_TEST_CASE_EXPORT = "TEST_CASE_EXPORT";
    String BIZ_TEST_CASE_IMPORT = "TEST_CASE_IMPORT";
    String BIZ_TEST_PLAN_CASE_EXPORT = "TEST_PLAN_CASE_EXPORT";
    String BIZ_TEST_REPORT_EXPORT = "TEST_REPORT_EXPORT";

    /**
     * 创建任务并立即调度执行；相同用户、类型和参数已有运行中任务时返回原任务。
     *
     * @param bizType   业务类型
     * @param taskName  任务名称
     * @param projectId 关联项目，可为空
     * @param params    任务参数，将序列化留档并计算指纹
     * @return 新建或已存在的任务
     */
    AsyncTask submit(String bizType, String taskName, String projectId, Map<String, Object> params);

    /**
     * 创建“全部任务导出”异步任务。
     */
    AsyncTask submitTaskExportAll();

    /**
     * 创建“选中任务导出”异步任务，并在创建前校验任务所属项目成员身份。
     */
    AsyncTask submitSelectedTaskExport(List<String> taskIds);

    /**
     * 保存上传的导入文件并创建异步导入任务。
     */
    AsyncTask submitTaskImport(org.springframework.web.multipart.MultipartFile file);

    /**
     * 创建项目列表异步导出任务，筛选条件与“我的项目”列表一致。
     */
    AsyncTask submitProjectExport(ProjectReqVO query);

    /**
     * 创建台账异步导出任务，筛选条件与台账列表一致。
     */
    AsyncTask submitLedgerExport(String keyword, Integer runStage, String leaderName, Long collegeId);

    /**
     * 分页查询当前用户任务。
     */
    PageInfo<AsyncTask> page(AsyncTaskQuery query);

    /**
     * 查询当前用户拥有的任务。
     */
    AsyncTask getOwned(String taskId);

    /**
     * 打开可下载结果，并校验归属、过期和销毁状态。
     */
    com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle openResult(String taskId);

    /**
     * 下载响应成功结束后销毁结果文件，释放磁盘。
     */
    void destroyAfterDownload(String taskId);

    /**
     * 用例异步导出：ids 非空导出选中，否则按用例库 + 模块筛选导出全部。
     */
    AsyncTask submitTestCaseExport(String libraryId, List<String> ids, String moduleId, Boolean includeSub);

    /**
     * 保存上传的用例导入文件并创建异步导入任务。
     */
    AsyncTask submitTestCaseImport(org.springframework.web.multipart.MultipartFile file, String libraryId, String moduleId);

    /**
     * 测试计划内用例异步导出。
     */
    AsyncTask submitPlanCasesExport(String planId, List<String> planCaseIds);

    /**
     * 测试报告 Word 文档异步导出。
     */
    AsyncTask submitTestReportExport(String reportId);

    /**
     * 清理过期结果文件。
     */
    int cleanExpiredResults();
}
