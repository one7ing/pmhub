import http from '@/lib/http'

/** 工作流通知中心 */
export const workflowNotifyPageApi = (params) => http.get('/workflow/notify/page', params)
export const workflowUnreadApi = () => http.get('/workflow/notify/unread-count')
export const workflowReadApi = (id) => http.post(`/workflow/notify/${id}/read`)

/** 项目侧通知 */
export const projectNotifyMyApi = () => http.get('/project/notify/my')
