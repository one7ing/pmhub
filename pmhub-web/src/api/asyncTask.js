import http from '@/lib/http'

/** 异步任务中心统一 API */
export const asyncTaskPageApi = (data) => http.post('/project/async-task/page', data)

/** 系统管理任务中心：聚合 system / project / workflow 三服务任务 */
export const systemAsyncTaskPageApi = (data) => http.post('/system/async-task/page', data)
export const systemAsyncTaskSummaryApi = () => http.get('/system/async-task/summary')
export const deleteAsyncTaskApi = (source, taskId) =>
  http.del(`/system/async-task/${encodeURIComponent(source)}/${encodeURIComponent(taskId)}`)

const RESULT_BASE = {
  project: '/project/async-task',
  workflow: '/workflow/async-task',
  system: '/system/async-task',
}

/** 按任务来源下载结果文件；onProgress 接收 { loaded, total, percent, indeterminate } */
export const asyncTaskResultApi = (taskId, source = 'project', onProgress) =>
  http.request({
    url: `${RESULT_BASE[source] || RESULT_BASE.project}/result/${encodeURIComponent(taskId)}`,
    method: 'GET',
    responseType: 'blob',
    onProgress,
  })

/** 任务（project 服务）异步导入导出 */
export const taskExportApi = (taskIds) =>
  http.post('/project/async-task/task/export', { taskIds })
export const taskExportAllApi = () => http.post('/project/async-task/task/export-all')
export const taskImportApi = (file, onProgress) => http.upload('/project/task/import', file, 'file', onProgress)
export const taskTemplateApi = (onProgress) =>
  http.request({ url: '/project/task/downloadTaskTemplate', method: 'POST', responseType: 'blob', onProgress })
export const taskDeliverableTemplateApi = (taskId, onProgress) =>
  http.request({
    url: `/project/task/file/downloadTemplate?taskId=${encodeURIComponent(taskId)}`,
    method: 'POST',
    responseType: 'blob',
    onProgress,
  })

/** 项目列表异步导出 */
export const projectExportApi = (data) =>
  http.post('/project/async-task/project/export', data || {})

/** 台账异步导出 */
export const ledgerExportApi = (params) =>
  http.request({ url: '/project/async-task/ledger/export', method: 'POST', params })

/** 申报列表异步导出（workflow 服务独立任务表） */
export const applyExportTaskApi = (params) =>
  http.post('/workflow/async-task/apply/export', params || {})

export const workflowAsyncTaskPageApi = (data) => http.post('/workflow/async-task/page', data)