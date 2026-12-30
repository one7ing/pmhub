import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { RefreshCw, ChevronRight, AlertTriangle } from 'lucide-react'
import { Switch } from '@/ui'
import { dashboardApi } from '@/api/monitor'
import {
  SERVICE_STATUS,
  fmtPct,
  fmtPctCompact,
  fmtCount,
  fmtMBPair,
  fmtTrendValue,
} from './monitorUtils'
import { appendSample, createDashboardSample, summarizeTrend } from './resourceTrend'
import { useMonitorPolling } from './useMonitorPolling'
import AreaTrendChart from './components/AreaTrendChart'
import DonutChart from './components/DonutChart'
import HBarList from './components/HBarList'

/** 自动刷新间隔 */
const AUTO_REFRESH_MS = 15000

const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'
const STATUS_DOT = {
  UP: 'bg-success',
  DEGRADED: 'bg-warning',
  DOWN: 'bg-danger',
  UNREGISTERED: 'bg-ink-5',
}
const STATUS_TEXT = {
  DEGRADED: 'text-warning-fg',
  DOWN: 'text-danger-fg',
  UNREGISTERED: 'text-ink-4',
}

const TREND_TABS = [
  { key: 'avgHeap', label: '堆使用率', title: '在线服务平均堆使用率' },
  { key: 'avgSysCpu', label: '系统 CPU', title: '在线服务平均系统 CPU' },
  { key: 'maxQueue', label: '队列水位', title: '有界线程池最高队列水位' },
]

const POOL_COLORS = {
  normal: 'var(--brand-500)',
  idle: 'var(--line-1)',
  warn: 'var(--warning)',
}

function clampPercent(value) {
  const n = Number(value)
  if (!Number.isFinite(n)) return 0
  return Math.min(100, Math.max(0, n))
}

/** 顶部概览指标卡：只展示结论、主数值和一行补充说明，不使用装饰性配色 */
function KpiCard({ label, value, suffix, sub, tone = 'default', subTitle, className = '' }) {
  const valueTone =
    tone === 'warning' ? 'text-warning' : tone === 'danger' ? 'text-danger' : 'text-ink-0'
  return (
    <section
      className={`${CARD} flex min-h-[92px] min-w-0 flex-col justify-between px-4 pb-3 pt-3 ${className}`}
    >
      <h3 className="text-xs font-normal leading-[18px] text-ink-3">{label}</h3>
      <div className="mt-1 flex items-baseline gap-1 whitespace-nowrap leading-[28px]">
        <b className={`font-num text-[24px] font-bold leading-[28px] ${valueTone}`}>{value}</b>
        {suffix && (
          <span className="font-num text-sm font-medium leading-[22px] text-ink-3">{suffix}</span>
        )}
      </div>
      <span
        className="mt-0.5 block truncate text-[11.5px] leading-4 text-ink-3"
        title={subTitle || sub}
      >
        {sub}
      </span>
    </section>
  )
}

export default function MonitorCenter() {
  const navigate = useNavigate()
  const [dashboard, setDashboard] = useState(null)
  const [samples, setSamples] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [failed, setFailed] = useState(false)
  const [auto, setAuto] = useState(true)
  const [trendTab, setTrendTab] = useState('avgHeap')

  const load = useCallback(async ({ silent = false } = {}) => {
    setRefreshing(true)
    try {
      const data = await dashboardApi({ silent })
      if (data) {
        setDashboard(data)
        setSamples((prev) => appendSample(prev, createDashboardSample(data)))
      }
      setFailed(false)
    } catch {
      setFailed(true)
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  useMonitorPolling({
    load: () => load({ silent: true }),
    intervalMs: AUTO_REFRESH_MS,
    enabled: auto,
  })

  const services = dashboard?.services || []
  const kpi = dashboard?.kpi || {}
  const attention = dashboard?.attention || []
  const poolSummary = dashboard?.poolSummary || { total: 0, normal: 0, idle: 0, warn: 0 }

  const heapAlertServices = useMemo(
    () => new Set(attention.filter((item) => item.type === 'HEAP_HIGH').map((item) => item.serviceName)),
    [attention],
  )

  const heapTop = useMemo(() => {
    return services
      .filter((service) => service.heapUsagePercent != null)
      .slice()
      .sort((a, b) => b.heapUsagePercent - a.heapUsagePercent)
      .slice(0, 5)
      .map((service) => ({
        key: service.serviceName,
        label: service.displayName,
        percent: service.heapUsagePercent,
        valueText: fmtPct(service.heapUsagePercent),
        warn: heapAlertServices.has(service.serviceName),
      }))
  }, [services, heapAlertServices])

  const queueTop = useMemo(() => {
    const rows = []
    services.forEach((service) => {
      ;(service.pools || []).forEach((pool) => {
        if (pool.queueUsagePercent == null) return
        const poolName = pool.businessName || pool.beanName
        rows.push({
          key: `${pool.instanceKey || service.serviceName}-${pool.beanName}`,
          label: `${service.displayName} · ${poolName}`,
          percent: pool.queueUsagePercent,
          valueText: fmtPctCompact(pool.queueUsagePercent),
          warn: pool.state === 'WARN',
          title: `${service.displayName} · 业务线程池：${poolName}${
            pool.businessName && pool.beanName ? `（${pool.beanName}）` : ''
          }`,
        })
      })
    })
    return rows.sort((a, b) => b.percent - a.percent).slice(0, 5)
  }, [services])

  const donutItems = useMemo(
    () => [
      { key: 'normal', label: '正常', value: poolSummary.normal, color: POOL_COLORS.normal },
      { key: 'idle', label: '空闲', value: poolSummary.idle, color: POOL_COLORS.idle },
      { key: 'warn', label: '关注', value: poolSummary.warn, color: POOL_COLORS.warn },
    ],
    [poolSummary],
  )

  const totalSubmissions = useMemo(
    () =>
      services.reduce(
        (sum, service) =>
          sum +
          (service.pools || []).reduce((poolSum, pool) => poolSum + (Number(pool.taskCount) || 0), 0),
        0,
      ),
    [services],
  )
  const totalRejections = kpi.totalRejections ?? 0

  const trendData = useMemo(
    () => samples.map((sample) => ({ t: sample.t, v: sample[trendTab] })),
    [samples, trendTab],
  )
  const trendStats = useMemo(() => summarizeTrend(trendData), [trendData])
  const trendMeta = TREND_TABS.find((item) => item.key === trendTab) || TREND_TABS[0]

  const updatedAt = dashboard?.generatedAt ? dashboard.generatedAt.slice(11) : '—'
  const serviceOnline =
    kpi.serviceOnline ??
    services.filter((service) => service.status === 'UP' || service.status === 'DEGRADED').length
  const serviceTotal = kpi.serviceTotal ?? services.length
  const instanceTotal =
    kpi.instanceTotal ?? services.reduce((sum, service) => sum + (Number(service.instanceCount) || 0), 0)
  const instanceOnline =
    kpi.instanceOnline ??
    services.reduce((sum, service) => sum + (Number(service.instanceCount) || 0), 0)
  const degradedCount = services.filter((service) => service.status === 'DEGRADED').length
  const poolWarnKpi = kpi.poolWarn ?? poolSummary.warn ?? 0
  const poolTotalKpi = kpi.poolTotal ?? poolSummary.total ?? 0
  const maxHeapService = kpi.maxHeapService || null
  const maxHeapAlert = maxHeapService ? heapAlertServices.has(maxHeapService.serviceName) : false
  const heapTopMax = heapTop.length ? heapTop[0].valueText : '—'
  const queueTopMax = queueTop.length ? queueTop[0].valueText : '—'

  let serviceSub = '全部服务运行正常'
  let serviceTone = 'default'
  if (serviceOnline < serviceTotal) {
    serviceSub = `有 ${serviceTotal - serviceOnline} 个服务未在线`
    serviceTone = 'warning'
  } else if (degradedCount > 0) {
    serviceSub = `${degradedCount} 个服务处于降级状态`
    serviceTone = 'warning'
  }

  let instanceSub = `${instanceTotal} 个实例均已接入采集`
  let instanceTone = 'default'
  if (instanceTotal === 0) {
    instanceSub = '暂无实例上报'
  } else if (instanceOnline < instanceTotal) {
    instanceSub = `有 ${instanceTotal - instanceOnline} 个实例未就绪`
    instanceTone = 'warning'
  }

  const poolSubText =
    poolTotalKpi === 0
      ? '暂无接入线程池'
      : `正常 ${poolSummary.normal ?? 0} · 空闲 ${poolSummary.idle ?? 0}`

  const maxHeapValue = maxHeapService ? fmtPct(maxHeapService.heapUsagePercent) : '—'
  const maxHeapSub = maxHeapService
    ? `${maxHeapService.displayName || maxHeapService.serviceName} · ${fmtMBPair(
        maxHeapService.heapUsedBytes,
        maxHeapService.heapMaxBytes,
      )}`
    : '暂无服务上报堆内存数据'

  const goService = (serviceName) => navigate(`/monitor/services/${encodeURIComponent(serviceName)}`)

  const header = (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
        <h1 className="text-[22px] font-bold leading-[30px] tracking-[0.3px] text-ink-1">监控中心</h1>
        <span className="text-xs text-ink-4">服务运行状态 · JVM 内存 · 业务线程池</span>
      </div>
      <div className="flex flex-wrap items-center gap-3.5 text-xs text-ink-3">
        <Switch checked={auto} onChange={setAuto} label="每 15 秒自动刷新" />
        <span className="font-mono text-ink-4">更新于 {updatedAt}</span>
        <button
          type="button"
          onClick={() => load()}
          disabled={refreshing}
          className="inline-flex h-[30px] items-center gap-1.5 rounded-[6px] border border-line-1 bg-surface-card px-3 text-ink-2 transition-colors hover:border-brand-500 hover:text-brand-600 disabled:opacity-60"
        >
          <RefreshCw size={13} className={refreshing ? 'animate-spin' : ''} />
          刷新
        </button>
      </div>
    </div>
  )

  if (loading && !dashboard) {
    return (
      <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
        <div className="flex flex-col gap-3.5">
          {header}
          <div className={`${CARD} flex h-[260px] items-center justify-center gap-2 text-sm text-ink-4`}>
            <RefreshCw size={16} className="animate-spin text-brand-500" />
            正在采集服务状态与线程池数据…
          </div>
        </div>
      </div>
    )
  }

  if (!dashboard && failed) {
    return (
      <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
        <div className="flex flex-col gap-3.5">
          {header}
          <div className={`${CARD} flex h-[260px] flex-col items-center justify-center gap-3 text-sm text-ink-3`}>
            <AlertTriangle size={22} className="text-warning" />
            监控数据获取失败，请确认监控服务可访问后重试
            <button
              type="button"
              onClick={() => load()}
              className="inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-2 bg-surface-card px-3 text-xs text-ink-2 hover:border-brand-500 hover:text-brand-600"
            >
              <RefreshCw size={13} />
              重新加载
            </button>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
      <div className="flex flex-col gap-3.5">
        {header}

        {failed && (
          <button
            type="button"
            onClick={() => load()}
            className="flex items-center gap-2 rounded-[6px] border border-warning-border bg-warning-bg px-3 py-2 text-left text-xs text-warning-fg"
          >
            <AlertTriangle size={14} className="shrink-0" />
            本次刷新失败，当前展示上次成功数据，点击重试
          </button>
        )}

        {/* 顶部概览指标 */}
        <div className="grid grid-cols-2 gap-3.5 md:grid-cols-3 xl:grid-cols-5">
          <KpiCard
            label="服务在线"
            value={serviceOnline}
            suffix={`/ ${serviceTotal}`}
            sub={serviceSub}
            tone={serviceTone}
          />
          <KpiCard
            label="实例在线"
            value={instanceOnline}
            suffix={`/ ${instanceTotal}`}
            sub={instanceSub}
            tone={instanceTone}
          />
          <KpiCard
            label="需关注线程池"
            value={poolWarnKpi}
            suffix={`/ ${poolTotalKpi}`}
            sub={poolSubText}
            tone={poolWarnKpi > 0 ? 'warning' : 'default'}
          />
          <KpiCard
            label="最高堆使用率"
            value={maxHeapValue}
            sub={maxHeapSub}
            tone={maxHeapAlert ? 'warning' : 'default'}
          />
          <KpiCard
            label="线程池累计拒绝"
            value={fmtCount(totalRejections)}
            suffix="次"
            sub={`累计提交 ${fmtCount(totalSubmissions)} 次`}
            className="col-span-2 sm:col-span-1"
          />
        </div>

        {/* 主体三列：服务列表 / 趋势与图表 / 需关注与堆排行 */}
        <div className="grid grid-cols-1 items-stretch gap-3.5 xl:grid-cols-[360px_minmax(0,1fr)_302px]">
          {/* 左侧：服务列表 */}
          <section className={`${CARD} flex min-w-0 flex-col overflow-hidden`}>
            <div className="flex min-h-[44px] items-center justify-between gap-2 px-4 pb-2 pt-3">
              <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">服务列表</h3>
              <span className="whitespace-nowrap text-xs text-ink-3">
                <b className="font-num font-semibold text-ink-1">
                  {serviceOnline} / {serviceTotal}
                </b>{' '}
                在线 · {instanceTotal} 实例
              </span>
            </div>
            <div className="flex flex-1 flex-col divide-y divide-line-3">
              {services.length === 0 && (
                <div className="py-8 text-center text-xs text-ink-4">未获取到服务列表</div>
              )}
              {services.map((service) => {
                const heapPct = service.heapUsagePercent
                const warnHeap = heapAlertServices.has(service.serviceName)
                const heapText = heapPct == null ? '—' : fmtPct(heapPct)
                const cpuText = service.systemCpuUsage == null ? '—' : fmtPct(service.systemCpuUsage)
                const hasPoolWarn = (service.poolWarnCount || 0) > 0
                const poolSupported = Boolean(service.threadPoolSupported)
                const statusLabel = (SERVICE_STATUS[service.status] || SERVICE_STATUS.UNREGISTERED).label
                const poolValue = poolSupported ? `${service.poolCount ?? 0}个` : '—'

                return (
                  <button
                    key={service.serviceName}
                    type="button"
                    onClick={() => goService(service.serviceName)}
                    title="查看服务详情"
                    className="group flex flex-1 flex-col justify-center gap-2 px-3.5 py-2.5 text-left transition-colors hover:bg-surface-hover"
                  >
                    <div className="flex min-w-0 items-center gap-1.5 leading-[18px]">
                      <i
                        className={`h-[7px] w-[7px] shrink-0 rounded-full ${
                          STATUS_DOT[service.status] || 'bg-ink-5'
                        }`}
                      />
                      <span className="shrink-0 text-[13px] font-bold text-ink-0">
                        {service.displayName}
                      </span>
                      <code className="min-w-0 flex-1 truncate font-mono text-[11px] text-ink-5">
                        {service.serviceName}
                      </code>
                      {service.status !== 'UP' && (
                        <span
                          className={`shrink-0 text-[11px] font-medium ${
                            STATUS_TEXT[service.status] || 'text-ink-4'
                          }`}
                        >
                          {statusLabel}
                        </span>
                      )}
                      <ChevronRight
                        size={14}
                        className="shrink-0 text-ink-5 transition-colors group-hover:text-brand-600"
                      />
                    </div>

                    <div className="grid grid-cols-[1.12fr_1fr_0.96fr_1.04fr] gap-2">
                      <div className="min-w-0">
                        <div className="flex items-baseline gap-1.5 whitespace-nowrap leading-[18px]">
                          <span className="text-[11px] text-ink-3">堆内存</span>
                          <b
                            className={`font-num text-[13px] font-bold ${
                              warnHeap ? 'text-warning' : heapPct == null ? 'text-ink-3' : 'text-ink-0'
                            }`}
                          >
                            {heapText}
                          </b>
                        </div>
                        <span className="mt-1 block h-1 overflow-hidden rounded-[2px] bg-line-3">
                          <span
                            className={`block h-full rounded-[2px] ${
                              warnHeap ? 'bg-warning' : 'bg-brand-500'
                            }`}
                            style={{ width: `${clampPercent(heapPct)}%` }}
                          />
                        </span>
                      </div>

                      <div className="min-w-0">
                        <div className="flex items-baseline gap-1.5 whitespace-nowrap leading-[18px]">
                          <span className="text-[11px] text-ink-3">CPU</span>
                          <b
                            className={`font-num text-[13px] font-bold ${
                              service.systemCpuUsage == null ? 'text-ink-3' : 'text-ink-0'
                            }`}
                          >
                            {cpuText}
                          </b>
                        </div>
                      </div>

                      <div className="min-w-0">
                        <div className="flex items-baseline gap-1.5 whitespace-nowrap leading-[18px]">
                          <span className="text-[11px] text-ink-3">实例</span>
                          <b className="font-num text-[13px] font-bold text-ink-0">
                            {service.instanceCount ?? 0}
                          </b>
                        </div>
                      </div>

                      <div className="min-w-0">
                        <div className="flex items-baseline gap-1.5 whitespace-nowrap leading-[18px]">
                          <span className="text-[11px] text-ink-3">线程池</span>
                          {poolSupported ? (
                            <b
                              className={`font-num text-[13px] font-bold ${
                                hasPoolWarn ? 'text-warning' : 'text-ink-0'
                              }`}
                              title={hasPoolWarn ? `${service.poolWarnCount} 个线程池需关注` : undefined}
                            >
                              {poolValue}
                            </b>
                          ) : (
                            <span className="text-[11px] text-ink-4">未接入</span>
                          )}
                        </div>
                      </div>
                    </div>
                  </button>
                )
              })}
            </div>
          </section>

          {/* 中间：趋势 + 环形图 + 队列水位 */}
          <div className="flex min-w-0 flex-col gap-3.5">
            <section className={`${CARD} flex h-[326px] flex-col`}>
              <div className="flex items-start justify-between gap-2.5 px-4 pb-1 pt-3">
                <div className="min-w-0">
                  <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">{trendMeta.title}</h3>
                  <div className="mt-1 flex flex-wrap items-baseline gap-x-4 gap-y-1 whitespace-nowrap text-xs text-ink-3">
                    <span>
                      当前
                      <b className="ml-1 font-num text-xl font-bold text-brand-600">
                        {fmtTrendValue(trendStats.current)}
                      </b>
                    </span>
                    <span>
                      最高
                      <b className="ml-1 font-num text-sm font-semibold text-ink-1">
                        {fmtTrendValue(trendStats.max)}
                      </b>
                    </span>
                    <span>
                      最低
                      <b className="ml-1 font-num text-sm font-semibold text-ink-1">
                        {fmtTrendValue(trendStats.min)}
                      </b>
                    </span>
                  </div>
                </div>
                <div className="flex flex-none gap-0.5 rounded-[6px] border border-line-3 bg-surface-subtle p-0.5">
                  {TREND_TABS.map((tab) => (
                    <button
                      key={tab.key}
                      type="button"
                      onClick={() => setTrendTab(tab.key)}
                      className={`whitespace-nowrap rounded-[4px] px-2.5 py-1 text-xs leading-[18px] transition-colors ${
                        trendTab === tab.key
                          ? 'bg-surface-card font-semibold text-brand-600 shadow-card'
                          : 'text-ink-2 hover:text-ink-0'
                      }`}
                    >
                      {tab.label}
                    </button>
                  ))}
                </div>
              </div>
              <div className="flex flex-1 items-center px-2.5 pb-2.5">
                <AreaTrendChart
                  data={trendData}
                  unit="%"
                  percent
                  height={230}
                  endLabelPrefix="当前 "
                  valueLabel={trendMeta.label}
                />
              </div>
            </section>

            <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 xl:h-[254px]">
              <section className={`${CARD} flex min-h-[244px] flex-col xl:h-full xl:min-h-0`}>
                <div className="flex min-h-[40px] items-center justify-between px-4 pb-2 pt-3">
                  <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">线程池状态分布</h3>
                  <span className="whitespace-nowrap text-xs text-ink-3">
                    共 <b className="font-num font-semibold text-ink-1">{poolSummary.total ?? 0}</b> 个
                  </span>
                </div>
                <div className="flex flex-1 items-center justify-center px-3 pb-1">
                  <DonutChart
                    items={donutItems}
                    total={poolSummary.total ?? 0}
                    centerLabel="业务线程池"
                  />
                </div>
                <div className="flex items-center justify-between gap-2 border-t border-line-3 px-4 pb-2.5 pt-2 text-xs text-ink-3">
                  <span className="whitespace-nowrap">
                    累计拒绝{' '}
                    <b className="font-num text-[13px] font-semibold text-ink-1">
                      {fmtCount(totalRejections)}
                    </b>{' '}
                    次
                  </span>
                  <span className="whitespace-nowrap">
                    累计提交{' '}
                    <b className="font-num text-[13px] font-semibold text-ink-1">
                      {fmtCount(totalSubmissions)}
                    </b>{' '}
                    次
                  </span>
                </div>
              </section>

              <section className={`${CARD} flex min-h-[244px] flex-col xl:h-full xl:min-h-0`}>
                <div className="flex min-h-[40px] items-center justify-between px-4 pb-2 pt-3">
                  <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">队列水位 TOP 5</h3>
                  <span className="whitespace-nowrap text-xs text-ink-3">
                    最高 <b className="font-num font-semibold text-ink-1">{queueTopMax}</b>
                  </span>
                </div>
                <div className="flex flex-1 flex-col justify-between px-4 pb-3.5 pt-1">
                  <HBarList
                    items={queueTop}
                    fill
                    metricLabel="队列水位"
                    emptyText="当前没有使用有界队列的线程池，暂无水位百分比。"
                  />
                </div>
              </section>
            </div>
          </div>

          {/* 右侧：需关注 + 堆使用率 TOP 5 */}
          <div className="flex min-w-0 flex-col gap-3.5">
            <section
              className={`${CARD} flex flex-none flex-col overflow-hidden`}
            >
              <div className="flex min-h-[40px] items-center justify-between px-4 pb-2 pt-3">
                <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">需关注</h3>
                <span
                  className={`whitespace-nowrap text-xs ${
                    attention.length > 0 ? 'font-semibold text-warning' : 'text-ink-3'
                  }`}
                >
                  <b className="font-num font-semibold">{attention.length}</b> 项
                </span>
              </div>

              {attention.length === 0 ? (
                <div className="flex h-[94px] flex-col items-center justify-center gap-1.5 pb-2 text-center">
                  <span className="inline-flex items-center gap-1.5 text-[13px] font-bold text-ink-1">
                    <i className="h-[7px] w-[7px] rounded-full bg-success" />
                    暂无异常
                  </span>
                  <span className="text-xs text-ink-4">服务状态、线程池与 JVM 内存均在正常范围</span>
                </div>
              ) : (
                <div className="max-h-[236px] overflow-y-auto">
                  {attention.map((item, index) => {
                    const isError = item.level === 'ERROR'
                    const poolName = item.poolBusinessName || item.poolBean
                    const title = `${item.displayName || item.serviceName}${poolName ? ` · ${poolName}` : ''}`
                    return (
                      <button
                        key={`${item.type}-${item.serviceName}-${item.instanceKey || ''}-${item.poolBean || ''}-${index}`}
                        type="button"
                        onClick={() => goService(item.serviceName)}
                        className="group flex w-full items-start gap-2 border-t border-line-3 px-4 py-2.5 text-left transition-colors first:border-t-0 hover:bg-surface-hover"
                      >
                        <i
                          className={`mt-[6px] h-1.5 w-1.5 shrink-0 rounded-full ${
                            isError ? 'bg-danger' : 'bg-warning'
                          }`}
                        />
                        <span className="min-w-0 flex-1">
                          <span className="flex items-center justify-between gap-2">
                            <b className="truncate text-[13px] font-semibold text-ink-1">{title}</b>
                            <em
                              className={`shrink-0 text-[11px] font-semibold not-italic ${
                                isError ? 'text-danger-fg' : 'text-warning-fg'
                              }`}
                            >
                              {isError ? '异常' : '关注'}
                            </em>
                          </span>
                          <span className="mt-0.5 block text-xs leading-5 text-ink-2">{item.message}</span>
                          {item.detail && (
                            <span className="mt-0.5 block text-[11px] leading-[18px] text-ink-4">
                              {item.detail}
                            </span>
                          )}
                        </span>
                        <ChevronRight
                          size={14}
                          className="mt-1 shrink-0 text-ink-5 transition-colors group-hover:text-brand-600"
                        />
                      </button>
                    )
                  })}
                </div>
              )}
            </section>

            <section className={`${CARD} flex min-h-0 flex-1 flex-col`}>
              <div className="flex min-h-[40px] items-center justify-between px-4 pb-2 pt-3">
                <h3 className="text-[15px] font-bold leading-[22px] text-ink-1">堆使用率 TOP 5</h3>
                <span className="whitespace-nowrap text-xs text-ink-3">
                  最高 <b className="font-num font-semibold text-ink-1">{heapTopMax}</b>
                </span>
              </div>
              <div className="flex flex-1 flex-col px-4 pb-3.5 pt-1.5">
                <HBarList items={heapTop} fill metricLabel="堆使用率" emptyText="暂无服务上报堆内存数据。" />
              </div>
            </section>
          </div>
        </div>
      </div>
    </div>
  )
}