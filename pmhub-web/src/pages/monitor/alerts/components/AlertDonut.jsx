import { useState } from 'react'
import { fmtNumber } from '../alertUtils'
import ChartTooltip from '../../components/ChartTooltip'

const RADIUS = 48
const CIRCUMFERENCE = 2 * Math.PI * RADIUS
const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'

/** 当前活动告警：环形图（总数 / 紧急 / 关注）+ 底部处理状态横条 */
export default function AlertDonut({ active = {} }) {
  const [hover, setHover] = useState(null)
  const total = Math.max(0, Number(active.total) || 0)
  const urgent = Math.max(0, Number(active.urgent) || 0)
  const attention = Math.max(0, Number(active.attention) || 0)
  const unacknowledged = Math.max(0, Number(active.unacknowledged) || 0)
  const processing = Math.max(0, Number(active.processing) || 0)
  const parts = [
    { key: 'urgent', label: '紧急', value: urgent, color: 'var(--danger)' },
    { key: 'attention', label: '关注', value: attention, color: 'var(--warning)' },
  ]
  const statusParts = [
    { key: 'UNACKNOWLEDGED', label: '未确认', value: unacknowledged, color: 'var(--ink-4)' },
    { key: 'PROCESSING', label: '处理中', value: processing, color: 'var(--brand-500)' },
  ]
  let offset = 0
  const statusBase = Math.max(1, unacknowledged + processing)
  const unackWidth = (unacknowledged / statusBase) * 100
  const processingWidth = (processing / statusBase) * 100
  const activeLevel = hover?.kind === 'level' ? hover.key : null
  const activeStatus = hover?.kind === 'status' ? hover.key : null
  const activeLevelPart = parts.find((part) => part.key === activeLevel)
  const activeStatusPart = statusParts.find((part) => part.key === activeStatus)
  const centerValue = activeLevelPart ? activeLevelPart.value : total
  const centerLabel = activeLevelPart ? activeLevelPart.label : '条活动'

  // 悬停图例、扇区或状态条时统一记录光标位置，用来跟随显示提示
  const showHover = (kind, key, event) => {
    setHover({ kind, key, x: event.clientX, y: event.clientY })
  }
  const moveHover = (event) => {
    setHover((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : prev))
  }
  const clearHover = () => setHover(null)
  const percentOfTotal = (value) => (total > 0 ? (value / total) * 100 : 0)

  return (
    <section className={`${CARD} flex h-[316px] min-w-0 flex-col px-5 pb-4 pt-4`}>
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-baseline gap-2">
          <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">当前活动告警</h3>
          <span className="text-xs text-ink-3">实时</span>
        </div>
        <span className="text-xs text-ink-3">
          <b className="font-num text-[14px] font-bold text-ink-0">{total}</b> 条
        </span>
      </div>

      <div className="flex flex-1 items-center justify-center gap-4 py-2">
        <svg width="150" height="150" viewBox="0 0 132 132" className="shrink-0" role="img" aria-label="当前活动告警级别分布">
          <circle cx="66" cy="66" r={RADIUS} fill="none" stroke="var(--line-3)" strokeWidth="14" />
          {total > 0 &&
            parts.map((part) => {
              if (part.value <= 0) return null
              const length = (part.value / total) * CIRCUMFERENCE
              const dashOffset = -offset
              offset += length
              const isActive = activeLevel === part.key
              const isDimmed = Boolean(activeLevel) && !isActive
              return (
                <circle
                  key={part.key}
                  data-donut-part={part.key}
                  cx="66"
                  cy="66"
                  r={RADIUS}
                  fill="none"
                  stroke={part.color}
                  strokeWidth={isActive ? 18 : 14}
                  strokeDasharray={`${length} ${CIRCUMFERENCE - length}`}
                  strokeDashoffset={dashOffset}
                  opacity={isDimmed ? 0.25 : 1}
                  transform="rotate(-90 66 66)"
                  style={{ transition: 'stroke-width 140ms ease, opacity 140ms ease', cursor: 'default' }}
                  onMouseEnter={(event) => showHover('level', part.key, event)}
                  onMouseMove={moveHover}
                  onMouseLeave={clearHover}
                />
              )
            })}
          <text
            x="66"
            y="65"
            textAnchor="middle"
            fontFamily="DIN Alternate, Bahnschrift, sans-serif"
            fontSize="30"
            fontWeight="700"
            fill={activeLevelPart ? activeLevelPart.color : 'var(--ink-0)'}
            pointerEvents="none"
          >
            {centerValue}
          </text>
          <text x="66" y="84" textAnchor="middle" fontSize="12" fill="var(--ink-3)" pointerEvents="none">
            {centerLabel}
          </text>
        </svg>

        <div className="flex min-w-0 flex-1 flex-col justify-center">
          {parts.map((part, index) => {
            const isActive = activeLevel === part.key
            return (
              <div
                key={part.key}
                data-donut-legend={part.key}
                className={`-mx-1.5 flex cursor-default items-baseline gap-2 rounded-[4px] px-1.5 py-2.5 transition-colors ${
                  index === 0 ? 'border-b border-line-3' : ''
                } ${isActive ? 'bg-surface-hover' : ''}`}
                onMouseEnter={(event) => showHover('level', part.key, event)}
                onMouseMove={moveHover}
                onMouseLeave={clearHover}
              >
                <i
                  className="h-2 w-2 shrink-0 translate-y-[-1px] rounded-full transition-transform"
                  style={{ background: part.color, transform: isActive ? 'scale(1.35)' : undefined }}
                />
                <span className={`text-[13px] transition-colors ${isActive ? 'text-ink-0' : 'text-ink-2'}`}>{part.label}</span>
                <span className="ml-auto font-num text-[22px] font-bold leading-7 text-ink-0">
                  {fmtNumber(part.value, 0)}
                </span>
                <span className="text-xs text-ink-3">条</span>
              </div>
            )
          })}
        </div>
      </div>

      {total > 0 ? (
        <div className="border-t border-line-3 pt-3">
          <div className="flex items-center justify-between gap-2 text-xs">
            <span className="text-ink-3">处理状态</span>
            <span className="text-ink-3">
              未确认 <b className="font-num text-[13px] font-bold text-ink-0">{unacknowledged}</b>
              <span className="mx-1.5 text-ink-5">·</span>
              处理中 <b className="font-num text-[13px] font-bold text-ink-0">{processing}</b>
            </span>
          </div>
          <div className="mt-2 flex h-2 w-full items-center gap-[2px] rounded-full bg-surface-subtle">
            {unacknowledged > 0 && (
              <span
                data-donut-status="UNACKNOWLEDGED"
                className="block h-full cursor-default rounded-full bg-ink-4 transition-opacity"
                style={{
                  width: `${unackWidth}%`,
                  opacity: activeStatus && activeStatus !== 'UNACKNOWLEDGED' ? 0.35 : 1,
                  transform: activeStatus === 'UNACKNOWLEDGED' ? 'scaleY(1.6)' : 'scaleY(1)',
                }}
                onMouseEnter={(event) => showHover('status', 'UNACKNOWLEDGED', event)}
                onMouseMove={moveHover}
                onMouseLeave={clearHover}
              />
            )}
            {processing > 0 && (
              <span
                data-donut-status="PROCESSING"
                className="block h-full cursor-default rounded-full bg-brand-500 transition-opacity"
                style={{
                  width: `${processingWidth}%`,
                  opacity: activeStatus && activeStatus !== 'PROCESSING' ? 0.35 : 1,
                  transform: activeStatus === 'PROCESSING' ? 'scaleY(1.6)' : 'scaleY(1)',
                }}
                onMouseEnter={(event) => showHover('status', 'PROCESSING', event)}
                onMouseMove={moveHover}
                onMouseLeave={clearHover}
              />
            )}
          </div>
          <div className="mt-2.5 flex items-center gap-4 text-xs text-ink-3">
            <span
              data-donut-status-legend="UNACKNOWLEDGED"
              className={`-mx-1 inline-flex cursor-default items-center gap-1.5 rounded-[3px] px-1 py-0.5 transition-colors ${
                activeStatus === 'UNACKNOWLEDGED' ? 'bg-surface-hover text-ink-1' : ''
              }`}
              onMouseEnter={(event) => showHover('status', 'UNACKNOWLEDGED', event)}
              onMouseMove={moveHover}
              onMouseLeave={clearHover}
            >
              <i className="h-1.5 w-1.5 rounded-full bg-ink-4" />
              未确认 {unacknowledged} 条
            </span>
            <span
              data-donut-status-legend="PROCESSING"
              className={`-mx-1 inline-flex cursor-default items-center gap-1.5 rounded-[3px] px-1 py-0.5 transition-colors ${
                activeStatus === 'PROCESSING' ? 'bg-surface-hover text-ink-1' : ''
              }`}
              onMouseEnter={(event) => showHover('status', 'PROCESSING', event)}
              onMouseMove={moveHover}
              onMouseLeave={clearHover}
            >
              <i className="h-1.5 w-1.5 rounded-full bg-brand-500" />
              处理中 {processing} 条
            </span>
          </div>
        </div>
      ) : (
        <div className="border-t border-line-3 pt-4 text-center text-xs text-ink-3">
          当前没有活动告警
        </div>
      )}

      {hover && activeLevelPart && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={`当前活动告警 · ${activeLevelPart.label}`}
          rows={[{ color: activeLevelPart.color, label: '告警条数', value: `${fmtNumber(activeLevelPart.value, 0)} 条` }]}
          footer={`占当前活动 ${fmtNumber(percentOfTotal(activeLevelPart.value), 1)}%`}
        />
      )}
      {hover && activeStatusPart && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={`处理状态 · ${activeStatusPart.label}`}
          rows={[{ color: activeStatusPart.color, label: '告警条数', value: `${fmtNumber(activeStatusPart.value, 0)} 条` }]}
          footer={`占当前活动 ${fmtNumber(percentOfTotal(activeStatusPart.value), 1)}%`}
        />
      )}
    </section>
  )
}