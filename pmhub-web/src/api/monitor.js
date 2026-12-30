import http from '@/lib/http'

/** 监控总览聚合数据（服务状态 / 线程池 / JVM 内存） */
export const dashboardApi = (cfg) => http.get('/monitor/dashboard', undefined, cfg)

/** 单个服务监控详情 */
export const serviceDetailApi = (serviceName, cfg) =>
  http.get(`/monitor/services/${encodeURIComponent(serviceName)}`, undefined, cfg)