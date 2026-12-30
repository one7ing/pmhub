import { useId, useState } from 'react'
import { useElementWidth } from '../useElementWidth'
import { fmtNumber } from '../alertUtils'
import ChartTooltip from '../../components/ChartTooltip'

const CHART_H = 232
const PAD = { top: 30, right: 18, bottom: 28, left: 36 }
const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'

/** 把 2 小时桶转成悬浮提示用的时间区间文案 */
function bucketRangeText(point, index, list) {
  const label = String(point?.label || '').trim()
  const isLast = index === list.length - 1 || label === '现在'
  if (isLast) return '现在 · 近 2 小时'
  const hour = Number.parseInt(label, 10)
  if (Number.isFinite(hour)) {
    const start = String(hour % 24).padStart(2, '0')
    const end = String((hour + 2) % 24).padStart(2, '0')
    return `${start}:00 - ${end}:00`
  }
  return label || `第 ${index + 1} 个时段`
}

/**
 * 近 24 小时告警态势：紧急 / 关注双系列面积折线。
 * 只消费接口返回的 12 个 2 小时桶，不造数、不补假点。
 */
export default function AlertTrendChart({ points = [], activeTotal = 0 }) {
  const [boxRef, boxWidth] = useElementWidth()
  const [hover, setHover] = useState(null)
  const gradientUrgent = `alert-trend-urgent-${useId().replace(/:/g, '')}`
  const gradientAttention = `alert-trend-attention-${useId().replace(/:/g, '')}`
  const list = Array.isArray(points) ? points : []
  const sumUrgent = list.reduce((sum, item) => sum + (Number(item?.urgent) || 0), 0)
  const sumAttention = list.reduce((sum, item) => sum + (Number(item?.attention) || 0), 0)
  const isEmpty = list.length === 0 || sumUrgent + sumAttention === 0

  const header = (
    <div className="flex flex-wrap items-center justify-between gap-2 px-5 pb-1 pt-4">
      <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">近 24 小时告警态势</h3>
      <div className="flex items-center gap-4 text-xs text-ink-3">
        <span className="inline-flex items-center gap-1.5">
          <i className="h-2 w-2 rounded-[2px] bg-danger" />
          紧急
          <b className="font-num text-[13px] font-bold text-ink-0">{sumUrgent}</b>
          条
        </span>
        <span className="inline-flex items-center gap-1.5">
          <i className="h-2 w-2 rounded-[2px] bg-warning" />
          关注
          <b className="font-num text-[13px] font-bold text-ink-0">{sumAttention}</b>
          条
        </span>
      </div>
    </div>
  )

  if (isEmpty) {
    return (
      <section className={`${CARD} flex h-[316px] min-w-0 flex-col`}>
        {header}
        <div className="flex flex-1 items-center justify-center text-[13px] text-ink-3">
          近 24 小时暂无告警记录
        </div>
      </section>
    )
  }

  const width = Math.max(320, boxWidth || 640)
  const innerW = width - PAD.left - PAD.right
  const innerH = CHART_H - PAD.top - PAD.bottom
  const bottomY = PAD.top + innerH
  const maxVal = Math.max(1, ...list.map((item) => Math.max(Number(item.urgent) || 0, Number(item.attention) || 0)))
  const step = Math.max(1, Math.ceil(maxVal / 4))
  const yMax = step * 4
  const xAt = (index) => (list.length <= 1 ? PAD.left + innerW / 2 : PAD.left + (index / (list.length - 1)) * innerW)
  const yAt = (value) => PAD.top + innerH - (Math.min(Number(value) || 0, yMax) / yMax) * innerH

  const buildLine = (key) =>
    list
      .map((item, index) => `${index === 0 ? 'M' : 'L'} ${xAt(index).toFixed(1)} ${yAt(item[key]).toFixed(1)}`)
      .join(' ')
  const buildArea = (key) => {
    const line = buildLine(key)
    if (!line) return ''
    return `${line} L ${xAt(list.length - 1).toFixed(1)} ${bottomY.toFixed(1)} L ${xAt(0).toFixed(1)} ${bottomY.toFixed(1)} Z`
  }
  const urgentLine = buildLine('urgent')
  const attentionLine = buildLine('attention')
  const urgentArea = buildArea('urgent')
  const attentionArea = buildArea('attention')
  const ticks = [0, 1, 2, 3, 4].map((i) => i * step)
  const denseLabels = width < 560
  const hoverIndex = hover ? hover.index : -1
  const hoveredPoint = hoverIndex >= 0 ? list[hoverIndex] : null

  // 鼠标移动时按最近的时间桶吸附，记录光标位置用于跟随提示
  const handlePlotMove = (event) => {
    const svg = event.currentTarget.ownerSVGElement || event.currentTarget
    const rect = svg.getBoundingClientRect()
    if (!rect.width) return
    const svgX = ((event.clientX - rect.left) / rect.width) * width
    const ratio = (svgX - PAD.left) / innerW
    const rawIndex = list.length <= 1 ? 0 : Math.round(ratio * (list.length - 1))
    const index = Math.min(list.length - 1, Math.max(0, rawIndex))
    setHover({ index, x: event.clientX, y: event.clientY })
  }

  const hoverUrgent = Number(hoveredPoint?.urgent) || 0
  const hoverAttention = Number(hoveredPoint?.attention) || 0
  const hoverTotal = hoverUrgent + hoverAttention

  return (
    <section className={`${CARD} flex h-[316px] min-w-0 flex-col`}>
      {header}
      <div ref={boxRef} className="min-h-0 flex-1 px-1 pb-1">
        <svg width={width} height={CHART_H} className="block max-w-full overflow-visible" role="img" aria-label="近 24 小时告警态势">
          <defs>
            <linearGradient id={gradientUrgent} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--danger)" stopOpacity="0.22" />
              <stop offset="100%" stopColor="var(--danger)" stopOpacity="0.02" />
            </linearGradient>
            <linearGradient id={gradientAttention} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--warning)" stopOpacity="0.22" />
              <stop offset="100%" stopColor="var(--warning)" stopOpacity="0.02" />
            </linearGradient>
          </defs>

          {ticks.map((tick) => {
            const y = yAt(tick)
            return (
              <g key={tick}>
                <line x1={PAD.left} x2={width - PAD.right} y1={y} y2={y} stroke="var(--line-3)" strokeWidth="1" />
                <text x={PAD.left - 8} y={y + 4} textAnchor="end" fontSize="12" fill="var(--ink-3)" style={{ fontVariantNumeric: 'tabular-nums' }}>
                  {tick}
                </text>
              </g>
            )
          })}

          <path d={attentionArea} fill={`url(#${gradientAttention})`} />
          <path d={urgentArea} fill={`url(#${gradientUrgent})`} />
          <path d={attentionLine} fill="none" stroke="var(--warning)" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
          <path d={urgentLine} fill="none" stroke="var(--danger)" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />

          {hoverIndex >= 0 && (
            <line
              x1={xAt(hoverIndex)}
              x2={xAt(hoverIndex)}
              y1={PAD.top}
              y2={bottomY}
              stroke="var(--brand-300)"
              strokeWidth="1"
              strokeDasharray="3 3"
              pointerEvents="none"
            />
          )}

          {list.map((item, index) => {
            const active = index === hoverIndex
            return (
              <g key={`${item.bucketStart || index}-${index}`} pointerEvents="none">
                <circle
                  cx={xAt(index)}
                  cy={yAt(item.attention)}
                  r={active ? 5 : 3}
                  fill={active ? 'var(--warning)' : 'var(--bg-card)'}
                  stroke={active ? 'var(--bg-card)' : 'var(--warning)'}
                  strokeWidth="2"
                />
                <circle
                  cx={xAt(index)}
                  cy={yAt(item.urgent)}
                  r={active ? 5 : 3}
                  fill={active ? 'var(--danger)' : 'var(--bg-card)'}
                  stroke={active ? 'var(--bg-card)' : 'var(--danger)'}
                  strokeWidth="2"
                />
              </g>
            )
          })}

          {list.map((item, index) => {
            const isLast = index === list.length - 1
            if (denseLabels && !isLast && index % 2 === 1 && index !== 0) return null
            return (
              <text
                key={`label-${index}`}
                x={xAt(index)}
                y={CHART_H - 8}
                textAnchor="middle"
                fontSize="12"
                fontWeight={isLast ? 600 : 400}
                fill={isLast ? 'var(--brand-600)' : 'var(--ink-3)'}
                pointerEvents="none"
              >
                {item.label || (isLast ? '现在' : '')}
              </text>
            )
          })}

          <text x={width - PAD.right} y="16" textAnchor="end" fontSize="12" fontWeight="600" fill="var(--ink-2)" pointerEvents="none">
            当前 {fmtNumber(activeTotal, 0)} 条活动
          </text>

          <rect
            data-chart-overlay="trend"
            x={PAD.left - 8}
            y={PAD.top - 8}
            width={innerW + 16}
            height={innerH + 16}
            fill="transparent"
            pointerEvents="all"
            style={{ cursor: 'crosshair' }}
            onMouseMove={handlePlotMove}
            onMouseLeave={() => setHover(null)}
          />
        </svg>
      </div>

      {hoveredPoint && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={bucketRangeText(hoveredPoint, hoverIndex, list)}
          rows={[
            { color: 'var(--danger)', label: '紧急', value: `${fmtNumber(hoverUrgent, 0)} 条` },
            { color: 'var(--warning)', label: '关注', value: `${fmtNumber(hoverAttention, 0)} 条` },
          ]}
          footer={hoverTotal > 0 ? `合计 ${fmtNumber(hoverTotal, 0)} 条` : '该时段无新增告警'}
        />
      )}
    </section>
  )
}