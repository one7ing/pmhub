import http from '@/lib/http'

/** 审批流配置（ApprovalFlowController） */
export const approvalFlowApi = (flowKey = 'PROJECT_APPLY') => http.get('/workflow/approval-flow', { flowKey })
export const approvalFlowGetApi = (flowKey = 'PROJECT_APPLY') => http.get('/workflow/approval-flow', { flowKey })
export const approvalFlowActiveApi = (flowKey = 'PROJECT_APPLY') =>
  http.get('/workflow/approval-flow/active', { flowKey })
export const approvalFlowNodesSaveApi = (data) => http.post('/workflow/approval-flow/nodes/save', data)
export const approvalUserOptionsApi = (params = {}) => http.get('/workflow/approval-flow/user-options', params)
export const approvalDeptOptionsApi = () => http.get('/workflow/approval-flow/dept-options')
export const approvalFlowListApi = (params = {}) => http.get('/workflow/approval-flow/list', params)
export const approvalFlowEnabledApi = () => http.get('/workflow/approval-flow/enabled')
export const approvalTypeSaveApi = (data) => http.post('/workflow/approval-flow/type/save', data)
export const approvalTypeStatusApi = (data) => http.post('/workflow/approval-flow/type/status', data)
export const approvalTypeDeleteApi = (id) => http.del(`/workflow/approval-flow/type/${id}`)
export const roleOptionApi = () => http.get('/system/role/optionselect')

/** 通知发件箱（NotifyOutboxController） */
export const outboxPageApi = (params) => http.get('/workflow/notify/outbox/page', params)
export const outboxResendApi = (id) => http.post(`/workflow/notify/outbox/${id}/resend`)
