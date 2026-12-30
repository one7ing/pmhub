import { canHandle, fmtDuration, handleMeta, levelMeta, parseTime } from '../alertUtils'

const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'
const ROW_GRID = 'grid grid-cols-[minmax(260px,310px)_minmax(360px,1fr)_190px] items-center gap-4'

const pad2 = (n) => String(n).padStart(2, '0')
const fmtHHmm = (ms) => {
  const date = new Date(ms)
  return `${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}
const fmtHHmmss = (ms) => {
  const date = new Date(ms)
  return `${fmtHHmm(ms)}:${pad2(date.getSeconds())}`
}

function resolveInterval(spanMs) {
  if (spanMs > 6 * 3600 * 1000) return 30 * 60 * 1000
  if (spanMs > 60 * 60 * 1000) return 10 * 60 * 1000
  if (spanMs > 20 * 60 * 1000) return 5 * 60 * 1000
  if (spanMs <= 5 * 60 * 1000) return 30 * 1000
  return 60 * 1000
}

/** 活动告警时间线：按触发时间到当前时刻绘制持续横条，点击整行或操作打开详情 */
export default function AlertTimeline({ items = [], generatedAt, onOpenDetail }) {
  const list = (Array.isArray(items) ? items : []).filter((item) => item && item.id !== null && item.id !== undefined)
  const parsedNow = parseTime(generatedAt)
  const nowMs = Number.isFinite(parsedNow) ? parsedNow : Date.now()

  const rows = list.map((item) => {
    const duration = Number.isFinite(Number(item.durationSeconds)) ? Math.max(0, Number(item.durationSeconds)) : 0
    const parsedTriggered = parseTime(item.triggeredAt)
    let triggered = Number.isFinite(parsedTriggered) ? parsedTriggered : nowMs - duration * 1000
    if (triggered > nowMs) triggered = nowMs - duration * 1000
    return { ...item, duration, triggered, barReady: true }
  })

  const earliest = rows.length ? Math.min(...rows.map((row) => row.triggered)) : nowMs
  const interval = resolveInterval(Math.max(60_000, nowMs - earliest))
  let axisStart = Math.floor(earliest / interval) * interval
  if (axisStart >= nowMs) axisStart = nowMs - interval
  const totalSpan = Math.max(1, nowMs - axisStart)
  const ticks = [0, 0.25, 0.5, 0.75, 1].map((ratio) => axisStart + totalSpan * ratio)
  // 短时间跨度只显示 HH:mm 会出现重复刻度，改为显示到秒
  const showSeconds = totalSpan <= 10 * 60 * 1000
  const fmtTick = showSeconds ? fmtHHmmss : fmtHHmm

  return (
    <section className={`${CARD} flex min-w-0 flex-col px-5 pb-3 pt-4`}>
      <div className="flex flex-wrap items-center justify-between gap-2 pb-1">
        <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">活动告警时间线</h3>
        <span className="text-xs text-ink-3">
          {list.length > 0 ? `${list.length} 条活动 · 点击条目查看详情与处理` : '实时展示当前活动告警'}
        </span>
      </div>

      {rows.length === 0 ? (
        <div className="flex flex-col items-center justify-center gap-1.5 py-10 text-center">
          <span className="inline-flex items-center gap-2 text-[13px] font-medium text-ink-2">
            <i className="h-2 w-2 rounded-full bg-success" />
            当前没有活动告警
          </span>
          <span className="text-xs text-ink-3">系统正在持续巡检，出现异常时会在这里按时间线展示</span>
        </div>
      ) : (
        <div className="overflow-x-auto">
          <div className="min-w-[920px]">
            <div className={`${ROW_GRID} border-b border-line-3 pb-1.5 text-xs text-ink-3`}>
              <span className="pl-[18px]">告警 / 当前值</span>
              <div className="relative h-5">
                {ticks.map((tickMs, index) => {
                  const percent = index * 25
                  const transform = index === 0 ? 'none' : index === 4 ? 'translateX(-100%)' : 'translateX(-50%)'
                  const isNow = index === 4
                  return (
                    <span
                      key={index}
                      className={`absolute top-0 whitespace-nowrap text-[12px] ${
                        isNow ? 'font-semibold text-brand-600' : 'text-ink-3'
                      }`}
                      style={{ left: `${percent}%`, transform }}
                    >
                      {isNow ? `现在 ${fmtTick(tickMs)}` : fmtTick(tickMs)}
                    </span>
                  )
                })}
              </div>
              <span className="pr-1 text-right">状态 / 处理</span>
            </div>

            <div className="max-h-[336px] overflow-y-auto">
              {rows.map((row) => {
                const lm = levelMeta(row.level)
                const hm = handleMeta(row.handleStatus)
                const rawWidth = ((nowMs - row.triggered) / totalSpan) * 100
                const widthPct = Math.min(100, Math.max(1.8, rawWidth))
                const leftPct = Math.min(100 - widthPct, Math.max(0, ((row.triggered - axisStart) / totalSpan) * 100))
                const title = `${row.serviceLabel || row.serviceName || '未知服务'} · ${row.targetName || ''}`
                const subText = `${row.metricName || '告警'} · 当前 ${row.currentValue || '—'}${
                  row.thresholdValue ? ` · 阈值 ${row.thresholdValue}` : ''
                }`
                const open = () => onOpenDetail?.(row.id)
                return (
                  <div
                    key={row.id}
                    role="button"
                    tabIndex={0}
                    onClick={open}
                    onKeyDown={(event) => {
                      if (event.key === 'Enter' || event.key === ' ') {
                        event.preventDefault()
                        open()
                      }
                    }}
                    className={`${ROW_GRID} group cursor-pointer border-b border-line-3 py-2.5 outline-none transition-colors last:border-b-0 hover:bg-surface-hover focus-visible:bg-surface-hover`}
                  >
                    <div className="flex min-w-0 items-start gap-2.5 pl-[4px]">
                      <i className={`mt-[6px] h-2 w-2 shrink-0 rounded-full ${lm.dot}`} />
                      <div className="min-w-0">
                        <div className="flex min-w-0 flex-wrap items-baseline gap-x-1.5 gap-y-0.5 leading-5">
                          <span className={`shrink-0 text-[13px] font-bold ${lm.text}`}>{lm.label}</span>
                          <span className="truncate text-[13px] font-semibold text-ink-0" title={title}>
                            {row.serviceLabel || row.serviceName || '未知服务'} · {row.targetName || '—'}
                          </span>
                        </div>
                        <div className="mt-0.5 truncate text-xs leading-[18px] text-ink-3" title={subText}>
                          {subText}
                        </div>
                      </div>
                    </div>

                    <div className="relative h-8">
                      <span
                        className="absolute right-0 top-0 h-full border-r border-dashed border-line-1"
                        aria-hidden="true"
                      />
                      <span
                        className="absolute top-1/2 h-[8px] -translate-y-1/2 rounded-full transition-[height] duration-150 group-hover:h-[10px]"
                        style={{ left: `${leftPct}%`, width: `${widthPct}%`, background: lm.color }}
                      />
                      <span
                        className="absolute top-1/2 h-[11px] w-[11px] -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-surface-card transition-transform duration-150 group-hover:scale-125"
                        style={{ left: '100%', background: lm.color }}
                      />
                    </div>

                    <div className="flex flex-col items-end gap-1">
                      <div className="flex items-center gap-1 whitespace-nowrap text-xs">
                        <i className={`h-1.5 w-1.5 shrink-0 rounded-full ${hm.dot}`} />
                        <span className={`font-medium ${hm.text}`}>{hm.label}</span>
                        {row.handleStatus === 'PROCESSING' && row.handlerName && (
                          <span className="max-w-[64px] truncate text-ink-3" title={row.handlerName}>
                            · {row.handlerName}
                          </span>
                        )}
                        <span className="text-ink-3">· 持续 {fmtDuration(row.duration)}</span>
                      </div>
                      <button
                        type="button"
                        onClick={(event) => {
                          event.stopPropagation()
                          open()
                        }}
                        className="text-xs font-medium text-brand-600 transition-colors hover:text-brand-700"
                      >
                        {canHandle(row) ? '处理 →' : '查看 →'}
                      </button>
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        </div>
      )}
    </section>
  )
}