import http from '@/lib/http'

/** 落地任务投递（申报服务 workflow） */
export const pageDispatchApi = (params) => http.get('/workflow/landing/dispatch/page', params)
export const resendDispatchApi = (id) => http.post(`/workflow/landing/dispatch/${id}/resend`)

/** 落地任务执行（项目服务 project） */
export const pageLandingTaskApi = (params) => http.get('/project/landing/task/page', params)
export const retryLandingTaskApi = (id) => http.post(`/project/landing/task/${id}/retry`)