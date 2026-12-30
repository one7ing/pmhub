import { useId, useState } from 'react'
import { useElementWidth } from '../useElementWidth'
import { fmtNumber } from '../alertUtils'
import ChartTooltip from '../../components/ChartTooltip'

const CHART_H = 210
const PAD = { top: 28, right: 16, bottom: 28, left: 36 }
const CARD = 'rounded-[8px] border border-line-2 bg-surface-card shadow-card'

function niceMax(value) {
  if (!(value > 0)) return 1
  const exponent = 10 ** Math.floor(Math.log10(value))
  const fraction = value / exponent
  const niceFraction = fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10
  return niceFraction * exponent
}

/** 近 7 天恢复时长：按自然日的平均恢复分钟折线，无数据的日期断开不画假 0 */
export default function RecoveryTrendChart({ recovery = {} }) {
  const [boxRef, boxWidth] = useElementWidth()
  const [hover, setHover] = useState(null)
  const gradientId = `recovery-${useId().replace(/:/g, '')}`
  const points = Array.isArray(recovery?.points) ? recovery.points : []
  const todayRecovered = Math.max(0, Number(recovery?.todayRecovered) || 0)
  const validPoints = points
    .map((point, index) => {
      const value = point?.avgRecoveryMinutes
      const numeric = value === null || value === undefined ? NaN : Number(value)
      return {
        index,
        date: point?.date || '',
        count: Number(point?.recoveredCount) || 0,
        value: Number.isFinite(numeric) ? numeric : null,
      }
    })
    .filter((point) => point.value !== null)
  const isEmpty = validPoints.length === 0
  const width = Math.max(280, boxWidth || 420)
  const safeHover = hover && hover.index >= 0 && hover.index < points.length ? hover : null
  const hoveredPoint = safeHover ? points[safeHover.index] : null
  const hoveredRaw = hoveredPoint?.avgRecoveryMinutes
  const hoveredNumeric = hoveredRaw === null || hoveredRaw === undefined ? NaN : Number(hoveredRaw)
  const hoveredValid = Number.isFinite(hoveredNumeric)
  const hoveredCount = Number(hoveredPoint?.recoveredCount) || 0

  // 鼠标在绘图区内移动时按最近的日期吸附，空值日期也给出“暂无记录”提示
  const handlePlotMove = (event) => {
    if (points.length === 0) return
    const svg = event.currentTarget
    const rect = svg.getBoundingClientRect()
    if (!rect.width || !rect.height) return
    const svgX = ((event.clientX - rect.left) / rect.width) * width
    const svgY = ((event.clientY - rect.top) / rect.height) * CHART_H
    const innerW = width - PAD.left - PAD.right
    const inPlotX = svgX >= PAD.left - 12 && svgX <= width - PAD.right + 12
    const inPlotY = svgY >= PAD.top - 10 && svgY <= CHART_H - PAD.bottom + 10
    if (!inPlotX || !inPlotY) {
      setHover(null)
      return
    }
    const ratio = (svgX - PAD.left) / innerW
    const rawIndex = points.length <= 1 ? 0 : Math.round(ratio * (points.length - 1))
    const index = Math.min(points.length - 1, Math.max(0, rawIndex))
    setHover({ index, x: event.clientX, y: event.clientY })
  }

  return (
    <section className={`${CARD} flex h-[318px] min-w-0 flex-col px-5 pb-3 pt-4`}>
      <div className="flex items-start justify-between gap-2">
        <h3 className="text-[15px] font-bold leading-[22px] text-ink-0">近 7 天恢复时长</h3>
        <span className="whitespace-nowrap text-xs text-ink-3">
          今日已恢复 <b className="font-num text-[13px] font-bold text-ink-0">{todayRecovered}</b> 条
        </span>
      </div>

      {isEmpty ? (
        <div className="flex flex-1 items-center justify-center text-[13px] text-ink-3">
          近 7 天暂无恢复记录
        </div>
      ) : (
        <div ref={boxRef} className="flex min-h-0 flex-1 items-center">
          <svg
            width={width}
            height={CHART_H}
            className="block max-w-full"
            style={{ cursor: 'crosshair' }}
            role="img"
            aria-label="近 7 天恢复时长"
            onMouseMove={handlePlotMove}
            onMouseLeave={() => setHover(null)}
          >
            <defs>
              <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="var(--brand-500)" stopOpacity="0.20" />
                <stop offset="100%" stopColor="var(--brand-500)" stopOpacity="0.02" />
              </linearGradient>
            </defs>
            <RecoveryPlot
              points={points}
              width={width}
              gradientId={gradientId}
              hoverIndex={safeHover ? safeHover.index : -1}
            />
          </svg>
        </div>
      )}

      {safeHover && hoveredPoint && (
        <ChartTooltip
          x={safeHover.x}
          y={safeHover.y}
          title={hoveredPoint.date || `第 ${safeHover.index + 1} 天`}
          rows={
            hoveredValid
              ? [
                  { color: 'var(--brand-500)', label: '平均恢复', value: `${fmtNumber(hoveredNumeric)} 分钟` },
                  { color: 'var(--ink-4)', label: '恢复条数', value: `${fmtNumber(hoveredCount, 0)} 条` },
                ]
              : [{ color: 'var(--ink-4)', label: '平均恢复', value: '—' }]
          }
          footer={hoveredValid ? '近 7 天平均恢复时长' : '当日暂无恢复记录'}
        />
      )}
    </section>
  )
}

function RecoveryPlot({ points, width, gradientId, hoverIndex = -1 }) {
  const innerW = width - PAD.left - PAD.right
  const innerH = CHART_H - PAD.top - PAD.bottom
  const bottomY = PAD.top + innerH
  const values = points
    .map((point) => point?.avgRecoveryMinutes)
    .filter((value) => value !== null && value !== undefined && Number.isFinite(Number(value)))
    .map(Number)
  const yMax = niceMax(Math.max(...values))
  const ticks = [0, yMax / 2, yMax]
  const n = points.length
  const xAt = (index) => (n <= 1 ? PAD.left + innerW / 2 : PAD.left + (index / (n - 1)) * innerW)
  const yAt = (value) => PAD.top + innerH - (Math.min(Math.max(Number(value) || 0, 0), yMax) / yMax) * innerH

  // 把连续有值的日期分成折线段，空值处断开而不是落到 0
  const segments = []
  let current = []
  points.forEach((point, index) => {
    const raw = point?.avgRecoveryMinutes
    const numeric = raw === null || raw === undefined ? NaN : Number(raw)
    if (Number.isFinite(numeric)) {
      current.push({ index, x: xAt(index), y: yAt(numeric), value: numeric, date: point?.date, count: Number(point?.recoveredCount) || 0 })
    } else if (current.length) {
      segments.push(current)
      current = []
    }
  })
  if (current.length) segments.push(current)

  const lastValid = segments.length ? segments[segments.length - 1][segments[segments.length - 1].length - 1] : null
  const tickDigits = yMax < 2 ? 1 : 0

  return (
    <>
      <text x={PAD.left} y="13" fontSize="12" fill="var(--ink-3)" pointerEvents="none">单位：分钟</text>

      {ticks.map((tick) => {
        const y = yAt(tick)
        return (
          <g key={tick} pointerEvents="none">
            <line x1={PAD.left} x2={width - PAD.right} y1={y} y2={y} stroke="var(--line-3)" strokeWidth="1" />
            <text x={PAD.left - 8} y={y + 4} textAnchor="end" fontSize="12" fill="var(--ink-3)" style={{ fontVariantNumeric: 'tabular-nums' }}>
              {fmtNumber(tick, tickDigits)}
            </text>
          </g>
        )
      })}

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

      {segments.map((segment, segIndex) =>
        segment.length > 1 ? (
          <g key={`seg-${segIndex}`} pointerEvents="none">
            <path
              d={`M ${segment[0].x.toFixed(1)} ${bottomY.toFixed(1)} ${segment
                .map((point) => `L ${point.x.toFixed(1)} ${point.y.toFixed(1)}`)
                .join(' ')} L ${segment[segment.length - 1].x.toFixed(1)} ${bottomY.toFixed(1)} Z`}
              fill={`url(#${gradientId})`}
            />
            <path
              d={segment.map((point, index) => `${index === 0 ? 'M' : 'L'} ${point.x.toFixed(1)} ${point.y.toFixed(1)}`).join(' ')}
              fill="none"
              stroke="var(--brand-500)"
              strokeWidth="2"
              strokeLinejoin="round"
              strokeLinecap="round"
            />
          </g>
        ) : null,
      )}

      {segments.flat().map((point) => {
        const isLast = lastValid && point.index === lastValid.index
        const isActive = point.index === hoverIndex
        return (
          <circle
            key={`dot-${point.index}`}
            data-recovery-dot={point.index}
            cx={point.x}
            cy={point.y}
            r={isActive ? 6 : isLast ? 4.5 : 3}
            fill={isActive || isLast ? 'var(--brand-500)' : 'var(--bg-card)'}
            stroke={isActive || isLast ? 'var(--bg-card)' : 'var(--brand-500)'}
            strokeWidth="2"
            pointerEvents="none"
          />
        )
      })}

      {points.map((point, index) => {
        const isLast = index === n - 1
        const day = point?.date ? String(point.date).slice(8, 10) : ''
        return (
          <text
            key={`x-${index}`}
            x={xAt(index)}
            y={CHART_H - 8}
            textAnchor="middle"
            fontSize="12"
            fontWeight={isLast ? 600 : 400}
            fill={isLast ? 'var(--ink-1)' : 'var(--ink-3)'}
            pointerEvents="none"
          >
            {day ? Number(day) : `D${index + 1}`}
          </text>
        )
      })}

      {lastValid && (
        <text
          x={lastValid.x > width - PAD.right - 46 ? lastValid.x - 6 : lastValid.x + 6}
          y={Math.max(14, lastValid.y - 10)}
          textAnchor={lastValid.x > width - PAD.right - 46 ? 'end' : 'start'}
          fontSize="12"
          fontWeight="700"
          fill="var(--ink-0)"
          pointerEvents="none"
        >
          {`${fmtNumber(lastValid.value)} 分钟`}
        </text>
      )}

      <rect
        data-chart-overlay="recovery"
        x={PAD.left - 12}
        y={PAD.top - 10}
        width={innerW + 24}
        height={innerH + 20}
        fill="transparent"
        pointerEvents="all"
      />
    </>
  )
}