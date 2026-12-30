import http from '@/lib/http'

/**
 * 测试管理接口（后端 /project/test/*）。
 * 列表分页接口后端返回 { rows, total }，由 backendAdapter 统一转成 { list, total }；
 * 其余接口直接返回后端 data 结构（对象 / 数组）。
 */

// ---------------------------- 概览 ----------------------------
export const testOverviewApi = (projectId) => http.get('/project/test/overview', { projectId })

// ---------------------------- 用例库 ----------------------------
export const testLibraryListApi = (keyword) => http.get('/project/test/library/list', { keyword })
export const testLibraryDetailApi = (id) => http.get(`/project/test/library/detail/${id}`)
export const testLibrarySaveApi = (data) => http.post('/project/test/library/save', data)
export const testLibraryDeleteApi = (id) => http.post('/project/test/library/delete', null, { params: { id } })
export const testLibraryFavoriteApi = (libraryId, favorite) =>
  http.post('/project/test/library/favorite', { libraryId, favorite })
export const testLibraryPermissionListApi = (libraryId) =>
  http.get('/project/test/library/permission/list', { libraryId })
export const testLibraryPermissionSaveApi = (data) => http.post('/project/test/library/permission/save', data)

// ---------------------------- 用例属性 / 属性配置 ----------------------------
export const testPropertyListApi = () => http.get('/project/test/property/list')
export const testPropertySaveApi = (data) => http.post('/project/test/property/save', data)
export const testPropertyDeleteApi = (id) => http.post('/project/test/property/delete', null, { params: { id } })
export const testPropertyConfigListApi = () => http.get('/project/test/property-config/list')
export const testPropertyConfigDetailApi = (id) => http.get(`/project/test/property-config/detail/${id}`)
export const testPropertyConfigSaveApi = (data) => http.post('/project/test/property-config/save', data)
export const testPropertyConfigCopyApi = (id) => http.post('/project/test/property-config/copy', null, { params: { id } })
export const testPropertyConfigDeleteApi = (id) => http.post('/project/test/property-config/delete', null, { params: { id } })

// ---------------------------- 功能模块 ----------------------------
export const testModuleTreeApi = (libraryId) => http.get('/project/test/module/tree', { libraryId })
export const testModuleSaveApi = (data) => http.post('/project/test/module/save', data)
export const testModuleDeleteApi = (id) => http.post('/project/test/module/delete', null, { params: { id } })
export const testModuleMoveApi = (data) => http.post('/project/test/module/move', data)

// ---------------------------- 用例 ----------------------------
export const testCasePageApi = (params) => http.get('/project/test/case/page', params)
export const testCaseDetailApi = (id) => http.get(`/project/test/case/detail/${id}`)
export const testCaseSaveApi = (data) => http.post('/project/test/case/save', data)
export const testCaseCopyApi = (id) => http.post('/project/test/case/copy', null, { params: { id } })
export const testCaseDeleteApi = (id) => http.post('/project/test/case/delete', null, { params: { id } })
export const testCaseToggleApi = (id, enabled) =>
  http.post('/project/test/case/toggle', null, { params: { id, enabled } })
export const testCaseBatchApi = (data) => http.post('/project/test/case/batch', data)

export const testCaseRecyclePageApi = (params) => http.get('/project/test/case/recycle/page', params)
export const testCaseRecycleRestoreApi = (ids) => http.post('/project/test/case/recycle/restore', { ids })
export const testCaseRecyclePurgeApi = (ids) => http.post('/project/test/case/recycle/purge', { ids })
export const testCaseRecycleClearApi = (libraryId) =>
  http.post('/project/test/case/recycle/clear', null, { params: { libraryId } })

export const testCaseImportTemplateApi = () =>
  http.get('/project/test/case/import/template', null, { responseType: 'blob' })
export const testCaseImportApi = (file, libraryId, moduleId) => {
  const qs = new URLSearchParams({ libraryId })
  if (moduleId) qs.set('moduleId', moduleId)
  return http.upload(`/project/test/case/import?${qs.toString()}`, file, 'file')
}
export const testCaseExportApi = (data) => http.post('/project/test/case/export', data)

// ---------------------------- 测试计划 ----------------------------
export const testPlanPageApi = (params) => http.get('/project/test/plan/page', params)
export const testPlanDetailApi = (planId) => http.get(`/project/test/plan/detail/${planId}`)
export const testPlanSaveApi = (data) => http.post('/project/test/plan/save', data)
export const testPlanStatusApi = (planId, status) => http.post('/project/test/plan/status', { planId, status })
export const testPlanDeleteApi = (planId) => http.post('/project/test/plan/delete', null, { params: { planId } })
export const testPlanAddCasesApi = (data) => http.post('/project/test/plan/addCases', data)
export const testPlanRemoveCaseApi = (planCaseId) =>
  http.post('/project/test/plan/removeCase', null, { params: { planCaseId } })
export const testPlanCaseBatchApi = (data) => http.post('/project/test/plan/case/batch', data)
export const testPlanCaseDetailApi = (planCaseId) => http.get(`/project/test/plan/case/detail/${planCaseId}`)
export const testPlanExecuteApi = (data) => http.post('/project/test/plan/execute', data)
export const testPlanExecuteAllApi = (planId) =>
  http.post('/project/test/plan/executeAll', null, { params: { planId } })
export const testPlanWorkItemAddApi = (data) => http.post('/project/test/plan/case/workItem/add', data)
export const testPlanWorkItemRemoveApi = (linkId) => http.post('/project/test/plan/case/workItem/remove', { linkId })
export const testPlanDefectCreateApi = (data) => http.post('/project/test/plan/case/defect', data)
export const testPlanConfigGetApi = (planId) => http.get('/project/test/plan/config', { planId })
export const testPlanConfigSaveApi = (data) => http.post('/project/test/plan/config', data)
export const testPlanPermissionListApi = (planId) => http.get('/project/test/plan/permission/list', { planId })
export const testPlanPermissionSaveApi = (data) => http.post('/project/test/plan/permission/save', data)
export const testPlanReportsApi = (planId) => http.get('/project/test/plan/reports', { planId })
export const testPlanExportCasesApi = (data) => http.post('/project/test/plan/exportCases', data)
export const testPlanPropertyConfigApi = () => http.get('/project/test/plan/property/config')
export const testPlanPropertyConfigSaveApi = (data) => http.post('/project/test/plan/property/config', data)

// ---------------------------- 测试报告 ----------------------------
export const testReportPageApi = (params) => http.get('/project/test/report/page', params)
export const testReportDetailApi = (id) => http.get(`/project/test/report/detail/${id}`)
export const testReportSaveApi = (data) => http.post('/project/test/report/save', data)
export const testReportSummaryApi = (id, summary) => http.post('/project/test/report/summary', { id, summary })
export const testReportRenameApi = (id, name) => http.post('/project/test/report/rename', { id, name })
export const testReportExportApi = (id) => http.post('/project/test/report/export', null, { params: { id } })
export const testReportDeleteApi = (id) => http.post('/project/test/report/delete', null, { params: { id } })

// ---------------------------- 报告模板 ----------------------------
export const testTemplateListApi = () => http.get('/project/test/report-template/list')
export const testTemplateDetailApi = (id) => http.get(`/project/test/report-template/detail/${id}`)
export const testTemplateSaveApi = (data) => http.post('/project/test/report-template/save', data)
export const testTemplateCopyApi = (id) => http.post('/project/test/report-template/copy', null, { params: { id } })
export const testTemplateDeleteApi = (id) => http.post('/project/test/report-template/delete', null, { params: { id } })