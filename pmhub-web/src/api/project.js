import http from '@/lib/http'

/** 项目（ProjectController + 阶段 / 成员 / 文件 / 动态） */
export const projectListApi = (data) => http.post('/project/list', data)
export const projectStageCountsApi = (data) => http.post('/project/stage-counts', data || {})
export const projectEditApi = (data) => http.post('/project/edit', data)
export const projectDetailApi = (projectId) => http.post('/project/detail', { projectId })
export const projectDeleteApi = (projectId) => http.del('/project/delete', { projectId })
export const projectArchiveApi = (projectId) => http.post('/project/archive', { projectId })
export const projectCancelArchiveApi = (projectId) => http.post('/project/cancelArchive', { projectId })
export const projectAllApi = () => http.get('/project/queryAllProject')
export const projectTaskListApi = (data) => http.post('/project/detail/taskList', data)
export const projectCollectApi = (projectId) => http.post('/project/collect', { projectId })
export const projectCancelCollectApi = (projectId) =>
  http.post('/project/cancelCollect', { projectId })
export const projectStatisticsApi = () => http.get('/project/statistics')
export const myProjectsApi = () => http.get('/project/select')
export const doingProjectsApi = () => http.get('/project/doing')

export const stageListApi = (projectId) => http.post('/project/stage/list', { projectId })

export const memberListApi = (data) => http.post('/project/member/list', data)
export const memberQueryApi = (projectId, keyword) =>
  http.post('/project/queryUserList', { projectId, keyword })
export const memberInviteApi = (data) => http.post('/project/inviteMemberList', data)
export const memberRemoveApi = (data) => http.post('/project/removeMemberList', data)

export const projectLogApi = (data) => http.post('/project/log/list', data)
export const burnDownApi = (projectId) => http.post('/project/task/burnDownChart', { projectId })

export { projectExportApi, ledgerExportApi } from '@/api/asyncTask'

/** 项目台账（立项后的执行视图） */
export const ledgerPageApi = (params) => http.get('/project/ledger/page', params)
export const ledgerDetailApi = (projectId) => http.get(`/project/ledger/detail/${projectId}`)
export const ledgerStatsApi = () => http.get('/project/ledger/stats')

/** 预算经费（ProjectExpenseController） */
export const expenseItemsApi = () => http.get('/project/expense/items')
export const expenseSummaryApi = (projectId) =>
  http.get('/project/expense/summary', { projectId })
export const expensePageApi = (params) => http.get('/project/expense/page', params)
export const expenseOverviewApi = () => http.get('/project/expense/overview')
export const expensePageByProjectApi = (params) => http.get('/project/expense/page-by-project', params)
export const expenseAddApi = (data) => http.post('/project/expense/add', data)
export const expenseDeleteApi = (id) => http.post('/project/expense/delete', null, { params: { id } })