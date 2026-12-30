/**
 * 浏览器内短时资源采样工具。
 * 不接时序库：样本只存在当前页面内存，最多保留最近 1 小时。
 */

export const SAMPLE_INTERVAL_MS = 15_000
export const MAX_SAMPLES = 240 // 15 秒 × 240 = 60 分钟
export const HEAP_WARNING_PERCENT = 85
export const QUEUE_WARNING_PERCENT = 80

function toFiniteNumber(value) {
  if (value == null || value === '') return null
  const n = Number(value)
  return Number.isFinite(n) ? n : null
}

/** 取所有有界队列中水位最高的线程池，无固定容量的池不参与百分比水位。 */
export function maxQueueUsage(pools) {
  const list = Array.isArray(pools?.list) ? pools.list : Array.isArray(pools) ? pools : []
  let max = null
  let poolName = ''

  list.forEach((pool) => {
    const usage = toFiniteNumber(pool?.queueUsagePercent)
    if (usage == null) return
    if (max == null || usage > max) {
      max = usage
      poolName = pool.beanName || ''
    }
  })

  return { value: max, poolName }
}

/** 把一次 runtime + 线程池响应整理成曲线样本。 */
export function createResourceSample({ at = Date.now(), runtime, pools } = {}) {
  const heapUsed = toFiniteNumber(runtime?.heapUsedBytes)
  const heapMax = toFiniteNumber(runtime?.heapMaxBytes)
  const queue = maxQueueUsage(pools)

  const heap = heapUsed != null && heapMax != null && heapMax > 0
    ? Math.min(100, Math.max(0, (heapUsed / heapMax) * 100))
    : null

  return {
    t: at,
    heap,
    cpu: toFiniteNumber(runtime?.systemCpuUsage),
    threads: toFiniteNumber(runtime?.threadLive),
    queue: queue.value,
    queuePool: queue.poolName,
  }
}

/** 把所有样本字段挑数值，判断这一条样本是否有可画的值。 */
export function hasSampleValue(sample) {
  if (!sample) return false
  return Object.entries(sample).some(([key, value]) => key !== 't' && toFiniteNumber(value) != null)
}

/** 总览页采样：在线服务平均堆使用率、平均系统 CPU、有界队列最高水位。 */
export function createDashboardSample(dashboard, at = Date.now()) {
  const services = Array.isArray(dashboard?.services) ? dashboard.services : []
  const heapValues = []
  const cpuValues = []
  const queueValues = []

  services.forEach((service) => {
    const heap = toFiniteNumber(service?.heapUsagePercent)
    if (heap != null) heapValues.push(heap)
    const cpu = toFiniteNumber(service?.systemCpuUsage)
    if (cpu != null) cpuValues.push(cpu)
    const pools = Array.isArray(service?.pools) ? service.pools : []
    pools.forEach((pool) => {
      const usage = toFiniteNumber(pool?.queueUsagePercent)
      if (usage != null) queueValues.push(usage)
    })
  })

  const avg = (list) => {
    if (!list.length) return null
    const total = list.reduce((sum, value) => sum + value, 0)
    return Math.round((total / list.length) * 10) / 10
  }

  return {
    t: at,
    avgHeap: avg(heapValues),
    avgSysCpu: avg(cpuValues),
    maxQueue: queueValues.length ? Math.max(...queueValues) : null,
  }
}

/** 服务详情页采样：堆使用率、系统 CPU、活跃线程、该服务有界线程池最高水位。 */
export function createServiceSample(service, at = Date.now()) {
  const queue = maxQueueUsage(service?.pools)
  return {
    t: at,
    heap: toFiniteNumber(service?.heapUsagePercent),
    sysCpu: toFiniteNumber(service?.systemCpuUsage),
    threads: toFiniteNumber(service?.threadLive),
    maxQueue: queue.value,
  }
}

/** 限制为最近 1 小时的样本，避免长时间打开页面后内存持续增长。 */
export function appendSample(samples, sample) {
  if (!hasSampleValue(sample)) return samples
  return [...samples, sample].slice(-MAX_SAMPLES)
}

/** 汇总趋势数据的当前值 / 最高值 / 最低值；无有效样本时三项均为 null。 */
export function summarizeTrend(data) {
  const valid = (Array.isArray(data) ? data : [])
    .map((item) => item?.v)
    .filter((value) => value !== null && value !== undefined && Number.isFinite(Number(value)))
    .map(Number)
  if (!valid.length) return { current: null, max: null, min: null }
  return {
    current: valid[valid.length - 1],
    max: Math.max(...valid),
    min: Math.min(...valid),
  }
}
