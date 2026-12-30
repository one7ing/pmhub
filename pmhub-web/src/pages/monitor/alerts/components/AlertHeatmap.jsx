import { useState } from 'react'
import { fmtNumber } from '../alertUtils'
import ChartTooltip from '../../components/ChartTooltip'

const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'
const MAX_ROWS = 6

const cellTone = (count) => {
  if (count <= 0) return 'bg-surface-subtle text-transparent'
  if (count === 1) return 'bg-warning-bg text-warning-fg'
  if (count === 2) return 'bg-warning/25 text-warning-fg'
  return 'bg-warning text-white'
}

/** 把列头标签转成提示里的时段说明 */
function bucketRangeText(label, index) {
  if (label === '现在') return '现在 · 当前 2 小时'
  const hour = Number.parseInt(label, 10)
  if (Number.isFinite(hour)) {
    const start = String(hour % 24).padStart(2, '0')
    const end = String((hour + 2) % 24).padStart(2, '0')
    return `${start}:00 - ${end}:00`
  }
  return `第 ${index + 1} 个时段`
}

/** 服务告警热力：服务 × 12 个 2 小时桶，最多展示 6 行 */
export default function AlertHeatmap({ rows = [], buckets = [] }) {
  const [hover, setHover] = useState(null)
  const list = Array.isArray(rows) ? rows : []
  const points = Array.isArray(buckets) ? buckets : []
  const visibleRows = list.slice(0, MAX_ROWS)
  const isEmpty = visibleRows.length === 0
  const labels = Array.from({ length: 12 }, (_, index) => {
    const point = points[index]
    if (point?.label) return point.label.replace('时', '')
    if (Array.isArray(visibleRows[0]?.buckets) && index === 11) return '现在'
    return ''
  })

  const hoveredRow = hover ? visibleRows[hover.rowIndex] : null
  const hoveredCount =
    hoveredRow && Array.isArray(hoveredRow.buckets) ? Number(hoveredRow.buckets[hover.cellIndex]) || 0 : 0
  const hoveredLabel = hover ? labels[hover.cellIndex] || '' : ''

  const showHover = (rowIndex, cellIndex, event) => {
    setHover({ rowIndex, cellIndex, x: event.clientX, y: event.clientY })
  }
  const moveHover = (event) => {
    setHover((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : prev))
  }

  return (
    <section className={`${CARD} flex h-[318px] min-w-0 flex-col px-5 pb-3 pt-4`}>
      <div className="flex items-start justify-between gap-2">
        <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">服务告警热力</h3>
        <span className="whitespace-nowrap text-xs text-ink-3">近 24 小时 · 每 2 小时</span>
      </div>

      {isEmpty ? (
        <div className="flex flex-1 items-center justify-center text-[13px] text-ink-3">
          近 24 小时暂无告警记录
        </div>
      ) : (
        <div className="mt-2 flex min-h-0 flex-1 flex-col">
          <div className="grid grid-cols-[54px_repeat(12,minmax(0,1fr))] gap-[3px] pb-1.5">
            <span />
            {labels.map((label, index) => (
              <span
                key={index}
                className={`whitespace-nowrap text-center font-num leading-4 ${
                  index === 11 ? 'text-[10px] font-semibold text-brand-600' : 'text-[11px] text-ink-3'
                }`}
              >
                {label}
              </span>
            ))}
          </div>

          <div className="flex min-h-0 flex-1 flex-col gap-[6px] overflow-y-auto" onMouseLeave={() => setHover(null)}>
            {visibleRows.map((row, rowIndex) => {
              const counts = Array.isArray(row.buckets) ? row.buckets : []
              const rowActive = hover?.rowIndex === rowIndex
              return (
                <div
                  key={row.serviceName || row.serviceLabel}
                  className="grid grid-cols-[54px_repeat(12,minmax(0,1fr))] items-center gap-[3px]"
                >
                  <span
                    className={`truncate pr-1 text-[12.5px] transition-colors ${
                      rowActive ? 'font-medium text-ink-0' : 'text-ink-2'
                    }`}
                    title={row.serviceLabel || row.serviceName}
                  >
                    {row.serviceLabel || row.serviceName}
                  </span>
                  {Array.from({ length: 12 }, (_, index) => {
                    const count = Number(counts[index]) || 0
                    const text = count <= 0 ? '' : count > 99 ? '99+' : String(count)
                    const isHovered = hover?.rowIndex === rowIndex && hover?.cellIndex === index
                    return (
                      <span
                        key={index}
                        data-heat-cell={`${rowIndex}-${index}`}
                        className={`relative flex h-[26px] cursor-default items-center justify-center rounded-[3px] font-num text-[12px] font-semibold leading-none transition-transform ${cellTone(
                          count,
                        )} ${isHovered ? 'z-10' : ''}`}
                        style={{
                          transform: isHovered ? 'scale(1.1)' : undefined,
                          boxShadow: isHovered ? '0 0 0 2px var(--brand-400)' : undefined,
                          transition: 'transform 120ms ease, box-shadow 120ms ease',
                        }}
                        onMouseEnter={(event) => showHover(rowIndex, index, event)}
                        onMouseMove={moveHover}
                        onMouseLeave={() => setHover(null)}
                      >
                        {count > 9 && count <= 99 ? (
                          <span className="text-[10px]">{text}</span>
                        ) : (
                          text
                        )}
                      </span>
                    )
                  })}
                </div>
              )
            })}
          </div>
        </div>
      )}

      <div className="mt-2 flex items-center justify-between gap-2 border-t border-line-3 pt-2.5 text-[11px] text-ink-3">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <span>告警条数</span>
          <span className="inline-flex items-center gap-1">
            <i className="h-3 w-3 rounded-[2px] bg-surface-subtle" />0
          </span>
          <span className="inline-flex items-center gap-1">
            <i className="h-3 w-3 rounded-[2px] bg-warning-bg" />1
          </span>
          <span className="inline-flex items-center gap-1">
            <i className="h-3 w-3 rounded-[2px] bg-warning/25" />2
          </span>
          <span className="inline-flex items-center gap-1">
            <i className="h-3 w-3 rounded-[2px] bg-warning" />3+
          </span>
        </div>
        {list.length > MAX_ROWS && (
          <span className="whitespace-nowrap">展示前 {MAX_ROWS} 个服务</span>
        )}
      </div>

      {hover && hoveredRow && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={`${hoveredRow.serviceLabel || hoveredRow.serviceName} · ${bucketRangeText(hoveredLabel, hover.cellIndex)}`}
          rows={[
            {
              color: hoveredCount > 0 ? 'var(--warning)' : 'var(--ink-4)',
              label: '告警条数',
              value: `${fmtNumber(hoveredCount, 0)} 条`,
            },
          ]}
          footer={hoveredCount > 0 ? '近 24 小时 · 每 2 小时统计' : '该时段无告警记录'}
        />
      )}
    </section>
  )
}