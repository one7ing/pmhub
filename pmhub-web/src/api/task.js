import http from '@/lib/http'
import { toDateTime } from '@/lib/format'

/** 工作项日期字段：仅保留开始时间，结束/截止时间能力已随逾期下线移除 */
const withTaskDates = (data = {}) => {
  const next = { ...data }
  if (data.beginTime !== undefined) next.beginTime = toDateTime(data.beginTime)
  return next
}

/** 任务 */
export const taskListApi = (data) => http.post('/project/task/list', data)
export const taskTypeCountsApi = (data) => http.post('/project/task/type-counts', data || {})
export const taskAddApi = (data) => http.post('/project/task/add', withTaskDates(data))
export const taskDeleteApi = (data) =>
  http.del('/project/task/delete', {
    taskIdList: data?.taskIdList || (data?.taskId ? [data.taskId] : []),
  })
export const taskDetailApi = (taskId) =>
  http.post('/project/task/detail', { taskId }).then((d) => ({ ...(d || {}), taskId }))
export const taskEditApi = (data) => http.post('/project/task/edit', withTaskDates(data))
export const taskExecutorApi = (projectId) => http.post('/project/task/queryExecutorList', { projectId })
export const taskChildApi = (taskId) => http.post('/project/task/queryChildTask', { taskId })
export const taskChildAddApi = (data) => http.post('/project/task/addChildTask', data)
export const taskLogApi = (data) => http.post('/project/task/log/list', data)
export const taskUsersApi = (taskId) => http.post('/project/task/queryUserList', { taskId })
export const taskCommentApi = (data) => http.post('/project/task/addComment', data)
export const taskMyListApi = (data) => http.post('/project/queryMyTaskList', { type: 1, ...data })
export {
  asyncTaskPageApi,
  asyncTaskResultApi,
  taskExportApi,
  taskExportAllApi,
  taskImportApi,
  taskTemplateApi,
  taskDeliverableTemplateApi,
  ledgerExportApi,
  applyExportTaskApi,
  workflowAsyncTaskPageApi,
} from '@/api/asyncTask'

/** 申报审批（workflow 服务） */
export const applyPageApi = (params) => http.get('/workflow/apply/page', params)
export const applyTodoApi = (params) => http.get('/workflow/apply/todo', params)
export const applyTodoCountApi = () => http.get('/workflow/apply/todo-count')
export const applyDashboardApi = () => http.get('/workflow/apply/dashboard')
export const applyDetailApi = (id) => http.get(`/workflow/apply/${id}`)
export const applyTimelineApi = (id) => http.get(`/workflow/apply/${id}/timeline`)
export const applySaveApi = (data) => http.post('/workflow/apply/save', data)
export const applySubmitApi = (id, data) => http.post(`/workflow/apply/${id}/submit`, data)
export const applyApproveApi = (id, data) => http.post(`/workflow/apply/${id}/approve`, data)
export const applyRejectApi = (id, data) => http.post(`/workflow/apply/${id}/reject`, data)
export const applyWithdrawApi = (id) => http.post(`/workflow/apply/${id}/withdraw`)
export const applyDeleteApi = (id) => http.del(`/workflow/apply/${id}`)
export const applyFileUploadApi = (file, onProgress) =>
  http.upload('/workflow/apply/file/upload', file, 'file', onProgress)
export const applyFileListApi = (applyId) => http.get('/workflow/apply/file/list/' + applyId)
export const applyFileBindApi = (data) => http.post('/workflow/apply/file/bind', data)
export const applyFileDeleteApi = (fileId) =>
  http.post('/workflow/apply/file/delete', { fileId })
export const applyFileDownloadApi = (fileId) => http.get('/workflow/apply/file/download/' + fileId, {}, { responseType: 'blob' })
export const retryApplyFileRegisterApi = (fileId) =>
  http.post(`/workflow/apply/file/${encodeURIComponent(fileId)}/retry-register`)

/** 预警提醒 */
export const notifyPageApi = (data) => http.post('/project/notify/page', data)
export const notifyStatsApi = (data) => http.post('/project/notify/stats', data)
export const notifyReadApi = (ids) => http.post('/project/notify/read', { ids })
export const notifyHandleApi = (ids) => http.post('/project/notify/handle', { ids })
