import { useState } from 'react'
import { fmtNumber } from '../alertUtils'
import ChartTooltip from '../../components/ChartTooltip'

const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'

/** 各服务告警分布：近 24 小时按服务横向堆叠条（紧急 / 关注） */
export default function AlertServiceBars({ items = [] }) {
  const [hover, setHover] = useState(null)
  const list = (Array.isArray(items) ? items : []).filter((item) => item && Number(item.total) > 0)
  const totalAll = list.reduce((sum, item) => sum + (Number(item.total) || 0), 0)
  const maxTotal = Math.max(1, ...list.map((item) => Number(item.total) || 0))
  const isEmpty = list.length === 0

  const header = (
    <div className="flex flex-wrap items-center justify-between gap-2 px-5 pb-1 pt-4">
      <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">各服务告警分布</h3>
      <div className="flex items-center gap-3.5 text-xs text-ink-3">
        <span className="inline-flex items-center gap-1.5">
          <i className="h-2 w-2 rounded-[2px] bg-danger" />
          紧急
        </span>
        <span className="inline-flex items-center gap-1.5">
          <i className="h-2 w-2 rounded-[2px] bg-warning" />
          关注
        </span>
      </div>
    </div>
  )

  if (isEmpty) {
    return (
      <section className={`${CARD} flex h-[318px] min-w-0 flex-col`}>
        {header}
        <div className="flex flex-1 items-center justify-center text-[13px] text-ink-3">
          近 24 小时暂无告警记录
        </div>
      </section>
    )
  }

  const axisTicks = [0, 0.25, 0.5, 0.75, 1]
    .map((ratio) => fmtNumber(maxTotal * ratio, 0))
    .filter((value, index, arr) => arr.indexOf(value) === index)
  const hovered = hover ? list[hover.index] : null
  const hoveredUrgent = Number(hovered?.urgent) || 0
  const hoveredAttention = Number(hovered?.attention) || 0
  const hoveredTotal = Number(hovered?.total) || 0

  const showHover = (index, event) => {
    setHover({ index, x: event.clientX, y: event.clientY })
  }
  const moveHover = (event) => {
    setHover((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : prev))
  }

  return (
    <section className={`${CARD} flex h-[318px] min-w-0 flex-col px-5 pb-3 pt-0`}>
      {header}

      <div className="grid grid-cols-[68px_minmax(0,1fr)_22px] items-center gap-2 pb-1.5 pt-2 text-[11px] text-ink-4">
        <span />
        <div className="flex justify-between">
          {axisTicks.map((tick) => (
            <span key={tick} className="font-num tabular-nums">{tick}</span>
          ))}
        </div>
        <span />
      </div>

      <div className="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto pr-1 pt-1" onMouseLeave={() => setHover(null)}>
        {list.map((item, index) => {
          const total = Number(item.total) || 0
          const urgent = Number(item.urgent) || 0
          const attention = Number(item.attention) || 0
          const isHovered = hover?.index === index
          return (
            <div
              key={item.serviceName || item.serviceLabel}
              data-service-bar={item.serviceName || item.serviceLabel}
              className="grid cursor-default grid-cols-[68px_minmax(0,1fr)_22px] items-center gap-2"
              onMouseEnter={(event) => showHover(index, event)}
              onMouseMove={moveHover}
              onMouseLeave={() => setHover(null)}
            >
              <span
                className={`truncate text-[13px] leading-5 transition-colors ${
                  isHovered ? 'font-medium text-ink-0' : 'text-ink-2'
                }`}
              >
                {item.serviceLabel || item.serviceName}
              </span>
              <span
                className="relative block h-[10px] overflow-hidden rounded-[3px] bg-surface-subtle transition-shadow"
                style={{ boxShadow: isHovered ? '0 0 0 2px var(--brand-100)' : '0 0 0 2px transparent' }}
              >
                <span
                  className="absolute inset-y-0 left-0 flex overflow-hidden rounded-[3px]"
                  style={{ width: `${(total / maxTotal) * 100}%`, minWidth: 3 }}
                >
                  {urgent > 0 && (
                    <span className="block h-full bg-danger" style={{ width: `${(urgent / total) * 100}%` }} />
                  )}
                  {attention > 0 && (
                    <span className="block h-full bg-warning" style={{ width: `${(attention / total) * 100}%` }} />
                  )}
                </span>
              </span>
              <b
                className={`text-right font-num text-[13px] font-bold transition-colors ${
                  isHovered ? 'text-brand-600' : 'text-ink-0'
                }`}
              >
                {total}
              </b>
            </div>
          )
        })}
      </div>

      <div className="mt-2 flex items-center justify-between border-t border-line-3 pt-2.5 text-xs text-ink-3">
        <span>
          近 24 小时 · 共 <b className="font-num text-[13px] font-bold text-ink-0">{fmtNumber(totalAll, 0)}</b> 条
        </span>
        <span>按服务汇总</span>
      </div>

      {hovered && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={hovered.serviceLabel || hovered.serviceName}
          rows={[
            { color: 'var(--danger)', label: '紧急', value: `${fmtNumber(hoveredUrgent, 0)} 条` },
            { color: 'var(--warning)', label: '关注', value: `${fmtNumber(hoveredAttention, 0)} 条` },
          ]}
          footer={`合计 ${fmtNumber(hoveredTotal, 0)} 条 · 占近 24 小时 ${fmtNumber(
            totalAll > 0 ? (hoveredTotal / totalAll) * 100 : 0,
            1,
          )}%`}
        />
      )}
    </section>
  )
}