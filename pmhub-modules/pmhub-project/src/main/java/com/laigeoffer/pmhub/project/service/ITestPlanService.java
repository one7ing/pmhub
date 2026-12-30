package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.dto.TestDefectCreateDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestExecDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanAddDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanConfigDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPermissionSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanStatusDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestWorkItemAddDTO;
import com.laigeoffer.pmhub.project.domain.vo.test.PlanCaseExportVO;

import java.util.List;
import java.util.Map;

/**
 * 测试计划与用例执行。
 *
 * @author pmhub
 */
public interface ITestPlanService {

    /** 概览：我负责的计划、未完成的计划、共享用例库 */
    Map<String, Object> overview(String projectId);

    /** 计划分页（行含结果分布） */
    PageInfo<TcPlan> pagePlans(int pageNum, int pageSize, String projectId, String status, String keyword, String sort);

    /** 计划详情：计划 + 计划内用例 + 关联报告 */
    Map<String, Object> planDetail(String planId);

    /** 新建 / 修改计划 */
    String savePlan(TestPlanSaveDTO dto);

    /** 状态流转 */
    void updateStatus(TestPlanStatusDTO dto);

    /** 删除计划 */
    void deletePlan(String planId);

    /** 添加关联用例（跨用例库多选，重复跳过） */
    Map<String, Object> addCases(TestPlanAddDTO dto);

    /** 移除计划内某条用例 */
    void removeCase(String planCaseId);

    /** 计划内用例批量：SET_EXECUTOR / SET_RESULT / REMOVE / LINK_PLAN */
    Map<String, Object> batchCases(TestPlanCaseBatchDTO dto);

    /** 执行页详情 */
    Map<String, Object> caseDetail(String planCaseId);

    /** 保存执行结果 */
    Map<String, Object> execute(TestExecDTO dto);

    /** 全部未执行标为通过 */
    Map<String, Object> executeAll(String planId);

    /** 执行结果关联工作项 */
    List<Map<String, Object>> addResultWorkItems(TestWorkItemAddDTO dto);

    /** 解除执行结果的工作项关联 */
    void removeWorkItemLink(String linkId);

    /** 执行页提缺陷（写项目工作项表 + 关联） */
    Map<String, Object> createDefect(TestDefectCreateDTO dto);

    /** 读取计划执行配置（合并后的矩阵） */
    Map<String, Object> getConfig(String planId);

    /** 保存执行配置 */
    void saveConfig(TestPlanConfigDTO dto);

    /** 计划权限列表 */
    List<Map<String, Object>> permissionList(String planId);

    /** 保存计划权限 */
    void savePermissions(TestPlanPermissionSaveDTO dto);

    /** 计划关联的报告 */
    List<Map<String, Object>> planReports(String planId);

    /** 计划用例导出数据 */
    List<PlanCaseExportVO> exportRows(String planId, List<String> planCaseIds);
}