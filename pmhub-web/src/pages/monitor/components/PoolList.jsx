import { POOL_STATE, fmtCount } from '../monitorUtils'

const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'
const POOL_GRID =
  'grid grid-cols-[minmax(0,1.45fr)_160px_210px_112px_164px] items-center gap-x-[18px]'

const POOL_TYPE_LABEL = {
  COMMON: '普通线程池',
  SCHEDULED: '定时调度',
}

const STATE_TEXT = {
  NORMAL: 'text-success',
  WARN: 'text-warning-fg',
  IDLE: 'text-ink-4',
}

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

/**
 * 业务线程池列表：一个面板内按行展示每个池负责的业务与运行指标，不再拆成独立卡片。
 * pools 来自服务详情接口的 pools（多实例时为各实例线程池的扁平合并）。
 */
export default function PoolList({ pools = [], serviceName = '', supported = true }) {
  const total = pools.length
  const counts = { normal: 0, idle: 0, warn: 0 }
  pools.forEach((pool) => {
    const state = pool.state || 'NORMAL'
    if (state === 'WARN') counts.warn += 1
    else if (state === 'IDLE') counts.idle += 1
    else counts.normal += 1
  })

  return (
    <section>
      <div className="mb-2.5 flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <div className="flex flex-wrap items-baseline gap-2">
          <h2 className="text-[15px] font-bold leading-[22px] text-ink-1">业务线程池</h2>
          <small className="text-xs text-ink-4">
            {serviceName} · {supported ? `共 ${total} 个` : '未接入'}
          </small>
        </div>
        {total > 0 && (
          <div className="flex flex-wrap items-center gap-3.5 text-xs text-ink-3">
            <div className="flex h-1.5 w-[150px] overflow-hidden rounded-[3px] bg-line-3">
              {counts.normal > 0 && (
                <span
                  className="block h-full"
                  style={{ width: `${(counts.normal / total) * 100}%`, background: POOL_COLORS.normal }}
                />
              )}
              {counts.idle > 0 && (
                <span
                  className="block h-full"
                  style={{ width: `${(counts.idle / total) * 100}%`, background: POOL_COLORS.idle }}
                />
              )}
              {counts.warn > 0 && (
                <span
                  className="block h-full"
                  style={{ width: `${(counts.warn / total) * 100}%`, background: POOL_COLORS.warn }}
                />
              )}
            </div>
            <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
              <i className="h-1.5 w-1.5 rounded-full" style={{ background: POOL_COLORS.normal }} />
              正常 <b className="ml-0.5 font-num font-semibold text-ink-1">{counts.normal}</b>
            </span>
            <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
              <i className="h-1.5 w-1.5 rounded-full" style={{ background: POOL_COLORS.idle }} />
              空闲 <b className="ml-0.5 font-num font-semibold text-ink-1">{counts.idle}</b>
            </span>
            <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
              <i className="h-1.5 w-1.5 rounded-full" style={{ background: POOL_COLORS.warn }} />
              关注 <b className="ml-0.5 font-num font-semibold text-ink-1">{counts.warn}</b>
            </span>
          </div>
        )}
      </div>

      <div className={`${CARD} overflow-hidden`}>
        {total === 0 ? (
          <div className="px-4 py-10 text-center text-xs text-ink-4">
            {supported
              ? '服务已上报但暂未采集到线程池数据，稍后会自动刷新。'
              : '当前服务没有业务线程池，无需关注线程池指标。'}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <div className="min-w-[960px]">
              <div
                className={`${POOL_GRID} border-b border-line-2 bg-surface-subtle px-4 py-2 text-[11.5px] leading-[18px] text-ink-4`}
              >
                <span>线程池 / 业务职责</span>
                <span>活跃线程</span>
                <span>排队任务</span>
                <span>已完成</span>
                <span>累计拒绝</span>
              </div>
              {pools.map((pool, index) => (
                <PoolRow
                  key={`${pool.instanceKey || ''}-${pool.beanName || ''}-${index}`}
                  pool={pool}
                  first={index === 0}
                />
              ))}
            </div>
          </div>
        )}
      </div>
    </section>
  )
}

function PoolRow({ pool, first }) {
  const state = pool.state || 'NORMAL'
  const stateMeta = POOL_STATE[state] || POOL_STATE.NORMAL
  const stateClass = STATE_TEXT[state] || STATE_TEXT.NORMAL
  const title = pool.businessName || pool.beanName || '未登记线程池'
  const typeLabel = POOL_TYPE_LABEL[pool.poolType] || pool.poolType || '线程池'
  const responsibility = pool.responsibility || '未登记业务说明'
  const trigger = pool.trigger || '暂无业务直接提交'
  const impact = pool.impact || '未登记'

  // 定时调度池的 JDK maxSize 是 Integer.MAX_VALUE，页面按“按需扩展”表达，避免展示无意义的大数
  const unboundedMax = Number(pool.maxSize) >= 1000000
  const activeCount = Number(pool.activeCount) || 0
  const activeBase = unboundedMax ? Number(pool.coreSize) || 0 : Number(pool.maxSize) || 0
  const activeRatio = activeBase > 0 ? clampPercent((activeCount / activeBase) * 100) : 0

  const hasBoundedQueue = pool.queueCapacity != null && pool.queueUsagePercent != null
  const queueSize = Number(pool.queueSize) || 0
  const queueRatio = hasBoundedQueue ? clampPercent(pool.queueUsagePercent) : 0

  const rejectCount = Number(pool.rejectionCount) || 0
  const rejectWarn = rejectCount > 0 || pool.rejectionGrowing
  const strategy = pool.rejectionPolicyDesc || pool.rejectionPolicyType || '未上报'

  return (
    <div
      className={`${POOL_GRID} min-h-[106px] px-4 py-[13px] ${first ? '' : 'border-t border-line-3'}`}
    >
      <div className="min-w-0">
        <div className="flex min-w-0 items-center gap-2 leading-[18px]">
          <span
            className={`inline-flex shrink-0 items-center gap-1 whitespace-nowrap text-[11.5px] font-semibold ${stateClass}`}
          >
            <i className="h-1.5 w-1.5 rounded-full bg-current" />
            {stateMeta.label}
          </span>
          <span className="whitespace-nowrap text-[14px] font-bold text-ink-0">{title}</span>
          <span className="whitespace-nowrap rounded-[3px] border border-line-3 bg-surface-subtle px-1.5 py-px text-[11px] text-ink-4">
            {typeLabel}
          </span>
          <code
            className="ml-auto min-w-0 truncate font-mono text-[11px] text-ink-4"
            title={pool.beanName || ''}
          >
            {pool.beanName}
          </code>
        </div>
        <div className="mt-1.5 flex flex-col gap-px text-xs leading-[18px]">
          <DutyLine label="负责" value={responsibility} />
          <DutyLine label="触发" value={trigger} />
          <DutyLine label="满了" value={impact} />
        </div>
      </div>

      <div className="min-w-0">
        <div className="whitespace-nowrap font-num text-[17px] font-bold leading-[23px] text-ink-0">
          {fmtCount(activeCount)}
          <small className="ml-1 font-sans text-[11px] font-normal text-ink-4">
            / {activeBase} 当前
          </small>
        </div>
        <div className="mt-[3px] h-[5px] overflow-hidden rounded-[3px] bg-line-3">
          <span
            className={`block h-full rounded-[3px] ${state === 'WARN' ? 'bg-warning' : 'bg-brand-500'}`}
            style={{ width: `${activeRatio}%` }}
          />
        </div>
        <div className="mt-[3px] truncate text-[11px] leading-4 text-ink-4">
          {unboundedMax
            ? `按需扩展 · 核心 ${pool.coreSize ?? '—'}`
            : `最大 ${pool.maxSize ?? '—'} · 历史最大 ${pool.largestPoolSize ?? '—'}`}
        </div>
      </div>

      <div className="min-w-0">
        <div
          className={`whitespace-nowrap font-num text-[17px] font-bold leading-[23px] ${
            state === 'WARN' ? 'text-warning' : 'text-ink-0'
          }`}
        >
          {fmtCount(queueSize)}
          <small className="ml-1 font-sans text-[11px] font-normal text-ink-4">
            {hasBoundedQueue ? `/ ${fmtCount(pool.queueCapacity)}` : '无界队列'}
          </small>
        </div>
        <div className="mt-[3px] h-[5px] overflow-hidden rounded-[3px] bg-line-3">
          <span
            className={`block h-full rounded-[3px] ${state === 'WARN' ? 'bg-warning' : 'bg-brand-500'}`}
            style={{ width: `${queueRatio}%` }}
          />
        </div>
        <div className="mt-[3px] truncate text-[11px] leading-4 text-ink-4">
          {hasBoundedQueue ? `水位 ${Number(pool.queueUsagePercent).toFixed(1)}%` : '无固定容量'}
        </div>
      </div>

      <div className="min-w-0">
        <div className="whitespace-nowrap font-num text-[17px] font-bold leading-[23px] text-ink-0">
          {fmtCount(pool.completedTaskCount ?? 0)}
        </div>
        <div className="mt-[3px] truncate text-[11px] leading-4 text-ink-4">
          累计提交 {fmtCount(pool.taskCount ?? 0)}
        </div>
      </div>

      <div className="min-w-0">
        <div
          className={`flex items-center whitespace-nowrap font-num text-[17px] font-bold leading-[23px] ${
            rejectWarn ? 'text-warning' : 'text-ink-0'
          }`}
        >
          <i
            className={`mr-[5px] inline-block h-1.5 w-1.5 rounded-full ${
              rejectWarn ? 'bg-warning' : 'bg-success'
            }`}
          />
          {fmtCount(rejectCount)}
        </div>
        <div className="mt-[3px] truncate text-[11px] leading-4 text-ink-4" title={strategy}>
          策略：{strategy}
        </div>
        {pool.rejectionGrowing && (
          <div className="mt-0.5 truncate text-[11px] font-medium leading-4 text-warning-fg">
            较上次刷新有新增拒绝
          </div>
        )}
      </div>
    </div>
  )
}

function DutyLine({ label, value }) {
  return (
    <div className="flex gap-2 whitespace-nowrap">
      <span className="w-7 shrink-0 text-ink-4">{label}</span>
      <span className="min-w-0 truncate text-ink-2" title={value}>
        {value}
      </span>
    </div>
  )
}