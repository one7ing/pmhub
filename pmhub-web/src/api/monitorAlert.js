import http from '@/lib/http'

/** 告警看板总览：状态、统计、24 小时态势、分布、热力、恢复与时间线 */
export const alertOverviewApi = (cfg) => http.get('/monitor/alerts/overview', undefined, cfg)

/** 历史告警分页查询 */
export const alertHistoryApi = (params, cfg) => http.get('/monitor/alerts/history', params, cfg)

/** 单条告警详情（含各通道最近通知记录） */
export const alertDetailApi = (id, cfg) => http.get(`/monitor/alerts/${id}`, undefined, cfg)

/** 认领处理一条活动告警 */
export const alertHandleApi = (id, cfg) => http.post(`/monitor/alerts/${id}/handle`, {}, cfg)