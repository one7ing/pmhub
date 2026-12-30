package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseImportGroup;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleMoveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleSaveDTO;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseExportVO;

import java.util.List;
import java.util.Map;

/**
 * 测试用例库：功能模块树 + 用例 + 回收站 + 导入导出数据准备。
 *
 * @author pmhub
 */
public interface ITestCaseService {

    /** 模块树（含用例计数、所有用例与无所属模块计数） */
    Map<String, Object> moduleTree(String libraryId);

    /** 新建 / 修改模块 */
    String saveModule(TestModuleSaveDTO dto);

    /** 删除模块（有子模块或子用例禁止） */
    void deleteModule(String id);

    /** 移动 / 排序模块 */
    void moveModule(TestModuleMoveDTO dto);

    /** 用例分页 */
    PageInfo<TcCase> pageCases(int pageNum, int pageSize, String libraryId, String moduleId, Boolean includeSub,
                               String priority, String caseType, String keyword, String sort);

    /** 用例详情（步骤 + 自定义属性 + 关联工作项/缺陷） */
    TcCase caseDetail(String id);

    /** 新建 / 修改用例 */
    Map<String, Object> saveCase(TestCaseSaveDTO dto);

    /** 复制用例 */
    String copyCase(String id);

    /** 删除用例（进回收站） */
    void deleteCase(String id);

    /** 启用 / 停用 */
    void toggleCase(String id, Integer enabled);

    /** 批量：MOVE / COPY / DELETE / LINK_PLAN */
    Map<String, Object> batch(TestCaseBatchDTO dto);

    /** 回收站分页 */
    PageInfo<TcCase> recyclePage(int pageNum, int pageSize, String libraryId, String keyword);

    /** 回收站还原 */
    int restoreCases(List<String> ids);

    /** 回收站彻底删除 */
    int purgeCases(List<String> ids);

    /** 清空用例库回收站 */
    int clearRecycle(String libraryId);

    /** 导出数据准备 */
    List<TestCaseExportVO> exportRows(String libraryId, List<String> ids, String moduleId, Boolean includeSub);

    /** 导入一条分组后的用例（模块路径自动创建） */
    String importCase(String libraryId, String defaultModuleId, TestCaseImportGroup group);
}