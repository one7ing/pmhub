import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { RefreshCw, AlertTriangle, ArrowLeft } from 'lucide-react'
import { Switch } from '@/ui'
import { serviceDetailApi } from '@/api/monitor'
import {
  fmtClock,
  fmtUptimeLong,
  fmtStartTimeShort,
  fmtPct,
  fmtMB,
  fmtMBPair,
  fmtCount,
  fmtTrendValue,
  mbNumber,
} from './monitorUtils'
import { appendSample, createServiceSample, summarizeTrend } from './resourceTrend'
import { useMonitorPolling } from './useMonitorPolling'
import AreaTrendChart from './components/AreaTrendChart'
import PoolList from './components/PoolList'

const AUTO_REFRESH_MS = 15000
const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'

const STATUS_META = {
  UP: { label: '正常', dot: 'bg-success', text: 'text-success' },
  DEGRADED: { label: '关注', dot: 'bg-warning', text: 'text-warning-fg' },
  DOWN: { label: '异常', dot: 'bg-danger', text: 'text-danger-fg' },
  UNREGISTERED: { label: '未注册', dot: 'bg-ink-5', text: 'text-ink-4' },
}

const TREND_TABS = [
  { key: 'heap', label: '堆内存', unit: '%', percent: true },
  { key: 'sysCpu', label: '系统 CPU', unit: '%', percent: true },
  { key: 'threads', label: '活跃线程', unit: ' 个', percent: false },
  { key: 'maxQueue', label: '队列水位', unit: '%', percent: true },
]

function clampPercent(value) {
  const n = Number(value)
  if (!Number.isFinite(n)) return 0
  return Math.min(100, Math.max(0, n))
}

/** GC 累计暂停（秒）→ 展示值 + 单位。 */
function gcPauseParts(value) {
  if (value === null || value === undefined || value === '') return { value: '未上报', unit: '' }
  const n = Number(value)
  if (!Number.isFinite(n)) return { value: '未上报', unit: '' }
  if (n > 0 && n < 0.01) return { value: '<0.01', unit: 's' }
  return { value: n.toFixed(2), unit: 's' }
}

/** GC 单次最长暂停（秒）→ 毫秒更直观，超过 1 秒再按秒展示。 */
function gcMaxPauseParts(value) {
  if (value === null || value === undefined || value === '') return { value: '未上报', unit: '' }
  const n = Number(value)
  if (!Number.isFinite(n)) return { value: '未上报', unit: '' }
  const ms = n * 1000
  if (ms > 0 && ms < 1000) {
    const text = ms >= 10 ? ms.toFixed(0) : ms.toFixed(1)
    return { value: text, unit: 'ms' }
  }
  return { value: n.toFixed(2), unit: 's' }
}

/** 字节数 → 整数 MB 文本；空值返回 null，交给 UI 决定占位。 */
function mbLabel(bytes) {
  const mb = mbNumber(bytes)
  return mb == null ? null : `${mb} MB`
}

export default function ServiceDetailPage() {
  const { serviceName } = useParams()
  const navigate = useNavigate()
  const [data, setData] = useState(null)
  const [samples, setSamples] = useState([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [failed, setFailed] = useState(false)
  const [auto, setAuto] = useState(true)
  const [trendTab, setTrendTab] = useState('heap')
  const [lastUpdated, setLastUpdated] = useState(null)

  const load = useCallback(
    async ({ silent = false } = {}) => {
      if (!serviceName) return
      setRefreshing(true)
      try {
        const res = await serviceDetailApi(serviceName, { silent })
        if (res) {
          setData(res)
          setSamples((prev) => appendSample(prev, createServiceSample(res)))
          setLastUpdated(Date.now())
        }
        setFailed(false)
      } catch {
        setFailed(true)
      } finally {
        setLoading(false)
        setRefreshing(false)
      }
    },
    [serviceName],
  )

  useEffect(() => {
    setData(null)
    setSamples([])
    setLastUpdated(null)
    setLoading(true)
    setFailed(false)
    load()
  }, [load])

  useMonitorPolling({
    load: () => load({ silent: true }),
    intervalMs: AUTO_REFRESH_MS,
    enabled: auto && Boolean(serviceName),
  })

  const displayName = data?.displayName || serviceName
  const status = data?.status || 'UNREGISTERED'
  const statusMeta = STATUS_META[status] || STATUS_META.UNREGISTERED
  const pools = data?.pools || []
  const unregistered = status === 'UNREGISTERED'

  const trendMeta = TREND_TABS.find((item) => item.key === trendTab) || TREND_TABS[0]
  const trendData = useMemo(
    () => samples.map((sample) => ({ t: sample.t, v: sample[trendTab] })),
    [samples, trendTab],
  )
  const trendStats = useMemo(() => summarizeTrend(trendData), [trendData])

  const heapPercent = data?.heapUsagePercent
  const heapUsedMb = mbNumber(data?.heapUsedBytes)
  const heapMaxMb = mbNumber(data?.heapMaxBytes)
  const heapCommittedMb = mbNumber(data?.heapCommittedBytes)
  const heapUsedPct = clampPercent(
    heapPercent ?? (heapMaxMb > 0 && heapUsedMb != null ? (heapUsedMb / heapMaxMb) * 100 : 0),
  )
  const heapCommittedPct = clampPercent(
    heapMaxMb > 0 && heapCommittedMb != null ? (heapCommittedMb / heapMaxMb) * 100 : heapUsedPct,
  )
  const heapSettledPct = Math.max(heapUsedPct, heapCommittedPct)
  const heapFreePct = Math.max(0, heapSettledPct - heapUsedPct)
  const heapUsedLabel = mbLabel(data?.heapUsedBytes)
  const heapCommittedLabel = mbLabel(data?.heapCommittedBytes)
  const heapFreeMb =
    heapCommittedMb != null && heapUsedMb != null ? Math.max(0, heapCommittedMb - heapUsedMb) : null
  const heapFreeLabel = heapFreeMb == null ? null : `${heapFreeMb} MB`
  const heapUncommittedMb =
    heapMaxMb != null && heapCommittedMb != null ? Math.max(0, heapMaxMb - heapCommittedMb) : null
  const heapUncommittedLabel = heapUncommittedMb == null ? null : `${heapUncommittedMb} MB`

  const gcLivePercent =
    data?.gcLiveDataBytes != null && data?.gcMaxDataBytes > 0
      ? (Number(data.gcLiveDataBytes) / Number(data.gcMaxDataBytes)) * 100
      : null
  const gcCountLabel = fmtCount(data?.gcCount)
  const gcPause = gcPauseParts(data?.gcPauseSeconds)
  const gcMaxPause = gcMaxPauseParts(data?.gcMaxPauseSeconds)

  const metaParts = [`${data?.instanceCount ?? 0} 个实例`]
  if (!unregistered && data?.runningSeconds != null) {
    metaParts.push(`运行 ${fmtUptimeLong(data.runningSeconds)}`)
    metaParts.push(`启动于 ${fmtStartTimeShort(data.runningSeconds)}`)
  }

  const goDashboard = () => navigate('/monitor')

  const breadcrumb = (
    <nav className="flex items-center gap-1.5 text-xs text-ink-4">
      <button type="button" onClick={goDashboard} className="hover:text-brand-600">
        监控中心
      </button>
      <span>/</span>
      <span className="text-ink-2">{displayName}</span>
    </nav>
  )

  if (loading && !data) {
    return (
      <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
        <div className="flex flex-col gap-3.5">
          {breadcrumb}
          <div className={`${CARD} flex h-[260px] items-center justify-center gap-2 text-sm text-ink-4`}>
            <RefreshCw size={16} className="animate-spin text-brand-500" />
            正在加载服务监控详情…
          </div>
        </div>
      </div>
    )
  }

  if (!data && failed) {
    return (
      <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
        <div className="flex flex-col gap-3.5">
          {breadcrumb}
          <div className={`${CARD} flex h-[260px] flex-col items-center justify-center gap-3 text-sm text-ink-3`}>
            <AlertTriangle size={22} className="text-warning" />
            服务监控数据加载失败，服务可能不存在或监控服务不可访问
            <div className="flex gap-2">
              <button
                type="button"
                onClick={goDashboard}
                className="inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-2 bg-surface-card px-3 text-xs text-ink-2 hover:border-brand-500"
              >
                <ArrowLeft size={13} />
                返回监控中心
              </button>
              <button
                type="button"
                onClick={() => load()}
                className="inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-2 bg-surface-card px-3 text-xs text-ink-2 hover:border-brand-500 hover:text-brand-600"
              >
                <RefreshCw size={13} />
                重试
              </button>
            </div>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
      <div className="flex flex-col gap-3.5">
        {breadcrumb}

        {/* 标题行：实例数、运行时长、启动时间与刷新控制 */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex min-w-0 flex-wrap items-center gap-x-2.5 gap-y-1">
            <h1 className="text-[22px] font-bold leading-[30px] tracking-[0.3px] text-ink-1">{displayName}</h1>
            <code className="font-mono text-xs text-ink-4">{serviceName}</code>
            <span
              className={`inline-flex items-center gap-1.5 whitespace-nowrap text-xs font-semibold ${statusMeta.text}`}
            >
              <i className={`h-[7px] w-[7px] rounded-full ${statusMeta.dot}`} />
              {statusMeta.label}
            </span>
            <span className="ml-0.5 whitespace-nowrap border-l border-line-2 pl-3 text-xs text-ink-3">
              {metaParts.join(' · ')}
            </span>
          </div>
          <div className="flex flex-none flex-wrap items-center gap-3.5 text-xs text-ink-3">
            <Switch checked={auto} onChange={setAuto} label="每 15 秒自动刷新" />
            <span className="font-mono text-ink-4">更新于 {fmtClock(lastUpdated)}</span>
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

        {unregistered ? (
          <div className={`${CARD} flex flex-col items-center justify-center gap-2 px-4 py-14 text-center`}>
            <AlertTriangle size={26} className="text-ink-4" />
            <b className="text-sm font-semibold text-ink-1">服务未注册到 Nacos</b>
            <p className="max-w-md text-xs leading-5 text-ink-4">
              该服务当前没有可用实例上报，监控数据为空。服务启动并注册到 Nacos 后，页面会在下一次刷新时自动恢复展示。
            </p>
            <button
              type="button"
              onClick={goDashboard}
              className="mt-2 inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-2 bg-surface-card px-3 text-xs text-ink-2 hover:border-brand-500"
            >
              <ArrowLeft size={13} />
              返回监控中心
            </button>
          </div>
        ) : (
          <>
            {/* 第一行：JVM 内存 + 该服务资源趋势 */}
            <div className="grid grid-cols-1 items-stretch gap-3.5 lg:grid-cols-[minmax(0,1.24fr)_minmax(0,1fr)]">
              <section className={`${CARD} flex min-h-[286px] flex-col lg:h-[286px]`}>
                <div className="flex min-h-[40px] items-center justify-between gap-2 px-4 pb-2 pt-3">
                  <h3 className="shrink-0 text-[15px] font-bold leading-[22px] text-ink-1">JVM 内存</h3>
                  <span className="shrink-0 whitespace-nowrap text-xs text-ink-3">
                    堆{' '}
                    <b className="font-num font-semibold text-ink-1">
                      {heapUsedMb ?? '—'} / {heapMaxMb ?? '—'} MB
                    </b>
                  </span>
                </div>

                <div className="flex min-h-0 flex-1 gap-3.5 px-4 pb-3.5 pt-1">
                  <div className="flex min-w-0 flex-1 flex-col justify-between py-0.5">
                    <div>
                      <div className="mb-[7px] flex items-baseline justify-between gap-2.5">
                        <span className="text-xs text-ink-3">堆内存已用 / 上限</span>
                        <span className="whitespace-nowrap font-num text-[12.5px] text-ink-3">
                          {fmtMBPair(data.heapUsedBytes, data.heapMaxBytes)}
                          <b className="ml-1.5 font-num text-[15px] font-bold text-ink-1">
                            {fmtPct(heapPercent)}
                          </b>
                        </span>
                      </div>
                      <div className="flex h-[18px] overflow-hidden rounded-[4px] bg-line-2">
                        <span className="block h-full bg-brand-500" style={{ width: `${heapUsedPct}%` }} />
                        <span className="block h-full bg-brand-200" style={{ width: `${heapFreePct}%` }} />
                      </div>
                      <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-ink-3">
                        <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
                          <i className="inline-block h-2 w-2 rounded-[2px] bg-brand-500" />
                          已用{' '}
                          <b className="font-num text-[12.5px] font-semibold text-ink-2">
                            {heapUsedLabel ?? '未上报'}
                          </b>
                        </span>
                        <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
                          <i className="inline-block h-2 w-2 rounded-[2px] bg-brand-200" />
                          已提交未用{' '}
                          <b className="font-num text-[12.5px] font-semibold text-ink-2">
                            {heapFreeLabel ?? '未上报'}
                          </b>
                        </span>
                        <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
                          <i className="inline-block h-2 w-2 rounded-[2px] bg-line-2" />
                          未提交{' '}
                          <b className="font-num text-[12.5px] font-semibold text-ink-2">
                            {heapUncommittedLabel ?? '未上报'}
                          </b>
                        </span>
                      </div>
                    </div>

                    <div>
                      <div className="mb-[7px] flex items-baseline justify-between gap-2.5">
                        <span className="text-xs text-ink-3">GC 后老年代存活 / 最大</span>
                        <span className="whitespace-nowrap font-num text-[12.5px] text-ink-3">
                          {fmtMBPair(data.gcLiveDataBytes, data.gcMaxDataBytes)}
                          <b className="ml-1.5 font-num text-[15px] font-bold text-ink-1">
                            {gcLivePercent == null ? '未上报' : fmtPct(gcLivePercent)}
                          </b>
                        </span>
                      </div>
                      <div className="h-2 overflow-hidden rounded-[4px] bg-line-3">
                        <span
                          className="block h-full rounded-[4px] bg-brand-500"
                          style={{ width: `${clampPercent(gcLivePercent)}%` }}
                        />
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-6 gap-y-1 border-t border-line-3 pt-2.5 text-xs text-ink-3">
                      <span className="whitespace-nowrap">
                        堆已提交
                        <b className="ml-1.5 font-num text-sm font-semibold text-ink-1">
                          {fmtMB(data.heapCommittedBytes)}
                        </b>
                      </span>
                      <span className="whitespace-nowrap">
                        非堆已用
                        <b className="ml-1.5 font-num text-sm font-semibold text-ink-1">
                          {fmtMB(data.nonHeapUsedBytes)}
                        </b>
                      </span>
                      <span className="whitespace-nowrap">
                        堆上限
                        <b className="ml-1.5 font-num text-sm font-semibold text-ink-1">
                          {fmtMB(data.heapMaxBytes)}
                        </b>
                      </span>
                    </div>
                  </div>

                  <div className="flex w-[176px] shrink-0 flex-col border-l border-line-3 py-0.5 pl-4 2xl:w-[208px] 2xl:pl-[18px]">
                    <div className="mb-1.5 text-xs text-ink-4">垃圾回收</div>
                    <GcRow
                      label="GC 次数"
                      value={gcCountLabel}
                      unit={gcCountLabel === '未上报' ? '' : '次'}
                    />
                    <GcRow label="累计暂停" value={gcPause.value} unit={gcPause.unit} />
                    <GcRow label="单次最长暂停" value={gcMaxPause.value} unit={gcMaxPause.unit} last />
                  </div>
                </div>
              </section>

              <section className={`${CARD} flex min-h-[286px] flex-col lg:h-[286px]`}>
                <div className="flex flex-wrap items-center justify-between gap-2 px-4 pt-3">
                  <h3 className="whitespace-nowrap text-[15px] font-bold leading-[22px] text-ink-1">
                    该服务资源趋势
                  </h3>
                  <div className="flex flex-none gap-px rounded-[6px] border border-line-3 bg-surface-subtle p-0.5">
                    {TREND_TABS.map((tab) => (
                      <button
                        key={tab.key}
                        type="button"
                        onClick={() => setTrendTab(tab.key)}
                        className={`whitespace-nowrap rounded-[4px] px-2 py-1 text-xs leading-[18px] transition-colors ${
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
                <div className="flex flex-wrap items-baseline gap-x-3.5 gap-y-1 px-4 pt-1.5 text-xs text-ink-3">
                  <span>
                    当前
                    <b className="ml-1 font-num text-xl font-bold text-brand-600">
                      {fmtTrendValue(trendStats.current, trendMeta)}
                    </b>
                  </span>
                  <span>
                    最高
                    <b className="ml-1 font-num text-sm font-semibold text-ink-1">
                      {fmtTrendValue(trendStats.max, trendMeta)}
                    </b>
                  </span>
                  <span>
                    最低
                    <b className="ml-1 font-num text-sm font-semibold text-ink-1">
                      {fmtTrendValue(trendStats.min, trendMeta)}
                    </b>
                  </span>
                </div>
                <div className="flex flex-1 items-center px-2.5 pb-2">
                  <AreaTrendChart
                    data={trendData}
                    unit={trendMeta.unit}
                    percent={trendMeta.percent}
                    height={190}
                    valueLabel={trendMeta.label}
                  />
                </div>
              </section>
            </div>

            {/* 业务线程池：单面板行列式列表 */}
            <PoolList
              pools={pools}
              serviceName={displayName}
              supported={Boolean(data.threadPoolSupported)}
            />

            <footer className="flex flex-wrap items-center gap-2.5 text-xs text-ink-4">
              <button
                type="button"
                onClick={goDashboard}
                className="inline-flex items-center gap-1 text-ink-3 hover:text-brand-600"
              >
                <ArrowLeft size={13} />
                返回监控中心
              </button>
            </footer>
          </>
        )}
      </div>
    </div>
  )
}

function GcRow({ label, value, unit, last = false }) {
  return (
    <div
      className={`flex flex-1 items-center justify-between gap-3 whitespace-nowrap text-xs text-ink-3 ${
        last ? '' : 'border-b border-line-3'
      }`}
    >
      <span>{label}</span>
      <b className="font-num text-[17px] font-bold text-ink-1">
        {value}
        {unit && <small className="ml-0.5 font-sans text-xs font-normal text-ink-4">{unit}</small>}
      </b>
    </div>
  )
}