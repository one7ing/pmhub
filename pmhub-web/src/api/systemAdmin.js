import http from '@/lib/http'

const taskExportPost = (url, params) => http.post(url, params || {})

/** 参数配置 */
export const configListApi = (params) => http.get('/system/config/list', params)
export const configAddApi = (data) => http.post('/system/config', data)
export const configEditApi = (data) => http.put('/system/config', data)
export const configDeleteApi = (ids) => http.del(`/system/config/${ids}`)
export const configDetailApi = (id) => http.get(`/system/config/${id}`)
export const configKeyApi = (key) => http.get(`/system/config/configKey/${encodeURIComponent(key)}`)
export const configRefreshApi = () => http.del('/system/config/refreshCache')
export const configExportApi = (params) => taskExportPost('/system/config/export', params)

/** 操作日志 / 登录日志 */
export const operLogListApi = (params) => http.get('/system/monitor/operlog/list', params)
export const operLogDeleteApi = (ids) => http.del(`/system/monitor/operlog/${ids}`)
export const operLogCleanApi = () => http.del('/system/monitor/operlog/clean')
export const operLogExportApi = (params) => taskExportPost('/system/monitor/operlog/export', params)

export const loginLogListApi = (params) => http.get('/system/monitor/logininfor/list', params)
export const loginLogDeleteApi = (ids) => http.del(`/system/monitor/logininfor/${ids}`)
export const loginLogCleanApi = () => http.del('/system/monitor/logininfor/clean')
export const loginLogUnlockApi = (userName) => http.get(`/system/monitor/logininfor/unlock/${encodeURIComponent(userName)}`)
export const loginLogExportApi = (params) => taskExportPost('/system/monitor/logininfor/export', params)