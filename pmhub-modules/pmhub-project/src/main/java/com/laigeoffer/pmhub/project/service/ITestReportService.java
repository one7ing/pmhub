package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.TcReport;
import com.laigeoffer.pmhub.project.domain.dto.TestReportSaveDTO;

import java.util.Map;

/**
 * 测试报告：保存报告定义（模板 + 关联计划），详情按计划执行数据实时聚合。
 *
 * @author pmhub
 */
public interface ITestReportService {

    /** 报告分页 */
    PageInfo<TcReport> pageReports(int pageNum, int pageSize, String projectId, String keyword, String sort);

    /** 报告详情（实时聚合） */
    Map<String, Object> reportDetail(String id);

    /** 新建 / 修改报告 */
    String saveReport(TestReportSaveDTO dto);

    /** 保存总结 */
    void updateSummary(String id, String summary);

    /** 重命名 */
    void rename(String id, String name);

    /** 删除报告 */
    void deleteReport(String id);
}