import { useEffect, useId, useRef, useState } from 'react'
import { fmtClock } from '../monitorUtils'
import ChartTooltip from './ChartTooltip'

const PAD = { top: 28, right: 16, bottom: 30, left: 46 }
const MIN_WIDTH = 280

/** 把任意步长收敛到 1 / 2 / 5 × 10^n，保证刻度值可读。 */
function niceStep(rawStep) {
  if (!Number.isFinite(rawStep) || rawStep <= 0) return 1
  const exponent = Math.floor(Math.log10(rawStep))
  const fraction = rawStep / 10 ** exponent
  let niceFraction = 10
  if (fraction <= 1) niceFraction = 1
  else if (fraction <= 2) niceFraction = 2
  else if (fraction <= 5) niceFraction = 5
  return niceFraction * 10 ** exponent
}

/**
 * 根据数据范围生成 3~5 条刻度：不强制从 0 起，短时波动也能看清趋势。
 * 百分比限制在 0~100 内，计数最小为 0。
 */
function buildScale(values, percent) {
  const dataMin = Math.min(...values)
  const dataMax = Math.max(...values)
  const dataSpan = dataMax - dataMin
  const pad = Math.max(dataSpan * 0.25, percent ? 2 : Math.max(2, dataMax * 0.05))
  let low = Math.max(0, dataMin - pad)
  let high = percent ? Math.min(100, dataMax + pad) : dataMax + pad
  if (high <= low) high = low + (percent ? 4 : 1)

  const step = niceStep((high - low) / 3)
  const start = Math.max(0, Math.floor(low / step) * step)
  let end = Math.ceil(high / step) * step
  if (percent) end = Math.min(100, end)
  if (end <= start) end = start + step * 3

  const count = Math.max(1, Math.round((end - start) / step))
  const ticks = Array.from({ length: count + 1 }, (_, index) => start + step * index)
  return { min: ticks[0], max: ticks[ticks.length - 1], ticks, step }
}

/**
 * 手写 SVG 面积趋势图：只消费已采样的点，不在组件内造数据。
 * 按容器实际宽度绘制，坐标与文字都按真实像素渲染，避免缩放后坐标文字变小变淡。
 * data: [{ t: 时间戳, v: 数值 | null }]
 */
export default function AreaTrendChart({
  data = [],
  unit = '%',
  percent = true,
  height = 196,
  endLabelPrefix = '',
  emptyText = '暂无趋势数据，稍后自动更新。',
  valueLabel = '当前值',
}) {
  const gradientId = `trend-${useId().replace(/:/g, '')}`
  const boxRef = useRef(null)
  const [boxWidth, setBoxWidth] = useState(0)
  const [hover, setHover] = useState(null)

  useEffect(() => {
    const el = boxRef.current
    if (!el) return undefined
    const update = () => {
      const width = Math.round(el.getBoundingClientRect().width)
      if (width > 0) setBoxWidth(width)
    }
    update()
    if (typeof ResizeObserver === 'undefined') return undefined
    const observer = new ResizeObserver(update)
    observer.observe(el)
    return () => observer.disconnect()
  }, [])

  const list = Array.isArray(data) ? data : []
  const valid = list
    .filter((item) => item && item.v !== null && item.v !== undefined && Number.isFinite(Number(item.v)))
    .map((item) => ({ t: Number(item.t), v: Number(item.v) }))

  if (!valid.length) {
    return (
      <div ref={boxRef} className="w-full">
        <div
          className="flex items-center justify-center rounded bg-surface-subtle text-[13px] text-ink-3"
          style={{ height }}
        >
          {emptyText}
        </div>
      </div>
    )
  }

  const width = Math.max(MIN_WIDTH, boxWidth || 560)
  const innerW = width - PAD.left - PAD.right
  const innerH = height - PAD.top - PAD.bottom
  const values = valid.map((item) => item.v)
  const scale = buildScale(values, percent)
  const yRange = scale.max - scale.min

  const times = list
    .map((item) => Number(item?.t))
    .filter((time) => Number.isFinite(time))
  const minT = times.length ? Math.min(...times) : 0
  const maxT = times.length ? Math.max(...times) : 0
  const span = Math.max(1, maxT - minT)
  const singleSample = maxT === minT

  const xAt = (time) =>
    singleSample ? PAD.left + innerW : PAD.left + ((time - minT) / span) * innerW
  const yAt = (value) => {
    const clamped = Math.min(scale.max, Math.max(scale.min, value))
    return PAD.top + innerH - ((clamped - scale.min) / yRange) * innerH
  }

  const coords = valid.map((item) => ({ x: xAt(item.t), y: yAt(item.v), value: item.v, t: item.t }))
  const linePath = coords
    .map((point, index) => `${index === 0 ? 'M' : 'L'} ${point.x.toFixed(1)} ${point.y.toFixed(1)}`)
    .join(' ')
  const bottomY = PAD.top + innerH
  const areaPath = coords.length > 1
    ? `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${bottomY} L ${coords[0].x.toFixed(1)} ${bottomY} Z`
    : ''
  const last = coords[coords.length - 1]
  const safeHover = hover && hover.index >= 0 && hover.index < coords.length ? hover : null
  const hoverPoint = safeHover ? coords[safeHover.index] : null

  const formatValue = (value) =>
    percent ? `${Number(value).toFixed(1)}%` : `${Math.round(Number(value))}${unit}`

  // 鼠标在绘图区内移动时按最近采样点吸附，记录光标位置用于跟随提示
  const handlePlotMove = (event) => {
    if (coords.length === 0) return
    const svg = event.currentTarget
    const rect = svg.getBoundingClientRect()
    if (!rect.width || !rect.height) return
    const svgX = ((event.clientX - rect.left) / rect.width) * width
    const svgY = ((event.clientY - rect.top) / rect.height) * height
    const inPlotX = svgX >= PAD.left - 12 && svgX <= width - PAD.right + 12
    const inPlotY = svgY >= PAD.top - 12 && svgY <= height - PAD.bottom + 12
    if (!inPlotX || !inPlotY) {
      setHover(null)
      return
    }
    let nearestIndex = 0
    let nearestDist = Infinity
    coords.forEach((point, index) => {
      const dist = Math.abs(point.x - svgX)
      if (dist < nearestDist) {
        nearestDist = dist
        nearestIndex = index
      }
    })
    setHover({ index: nearestIndex, x: event.clientX, y: event.clientY })
  }

  const formatTick = (tick) => {
    if (!percent) return `${Math.round(tick)}`
    const decimals = scale.step < 0.1 ? 2 : scale.step < 1 ? 1 : 0
    return `${Number(tick.toFixed(decimals))}%`
  }

  const labelCount = singleSample ? 1 : innerW >= 300 ? 5 : 4
  const rawLabels = Array.from({ length: labelCount }, (_, index) => ({
    time: singleSample ? maxT : minT + (span * index) / (labelCount - 1),
    ratio: singleSample ? 1 : index / (labelCount - 1),
    isLast: index === labelCount - 1,
  }))
  const allLabelTexts = rawLabels.map((item) => fmtClock(item.time))
  const labelItems = []
  if (new Set(allLabelTexts).size === 1) {
    // 只有一个采样点或样本落在同一秒时只保留最右端时间，避免重复标签堆叠
    const lastItem = rawLabels[rawLabels.length - 1]
    labelItems.push({ ...lastItem, text: allLabelTexts[allLabelTexts.length - 1] })
  } else {
    const seenTexts = new Set()
    rawLabels.forEach((item, index) => {
      const text = allLabelTexts[index]
      const lastText = allLabelTexts[allLabelTexts.length - 1]
      if (!item.isLast && (seenTexts.has(text) || text === lastText)) return
      seenTexts.add(text)
      labelItems.push({ ...item, text })
    })
  }

  const lastValueText = formatValue(last.value)
  const pointLabel =
    endLabelPrefix && percent ? `${endLabelPrefix}${last.value.toFixed(1)}%` : `${endLabelPrefix}${lastValueText}`

  return (
    <div ref={boxRef} className="w-full">
      <svg
        width="100%"
        height={height}
        viewBox={`0 0 ${width} ${height}`}
        role="img"
        aria-label="资源趋势图"
        style={{ display: 'block', cursor: 'crosshair' }}
        onMouseMove={handlePlotMove}
        onMouseLeave={() => setHover(null)}
      >
        <defs>
          <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="var(--brand-500)" stopOpacity="0.18" />
            <stop offset="100%" stopColor="var(--brand-500)" stopOpacity="0.02" />
          </linearGradient>
        </defs>

        <g stroke="var(--line-2)" strokeWidth="1" pointerEvents="none">
          {scale.ticks.map((tick) => {
            const y = yAt(tick)
            return <line key={tick} x1={PAD.left} y1={y} x2={width - PAD.right} y2={y} />
          })}
        </g>

        <g
          fontSize="13"
          fontWeight="500"
          fill="var(--ink-3)"
          fontFamily="Bahnschrift, DIN Alternate, sans-serif"
          textAnchor="end"
          pointerEvents="none"
        >
          {scale.ticks.map((tick) => (
            <text key={tick} x={PAD.left - 8} y={yAt(tick) + 4}>
              {formatTick(tick)}
            </text>
          ))}
        </g>

        {areaPath && <path d={areaPath} fill={`url(#${gradientId})`} pointerEvents="none" />}
        {linePath && coords.length > 1 && (
          <polyline
            points={coords.map((point) => `${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')}
            fill="none"
            stroke="var(--brand-500)"
            strokeWidth="2.5"
            strokeLinejoin="round"
            strokeLinecap="round"
            pointerEvents="none"
          />
        )}

        {hoverPoint && (
          <line
            x1={hoverPoint.x}
            x2={hoverPoint.x}
            y1={PAD.top}
            y2={bottomY}
            stroke="var(--brand-300)"
            strokeWidth="1"
            strokeDasharray="3 3"
            pointerEvents="none"
          />
        )}

        {last && (
          <>
            <circle
              cx={last.x}
              cy={last.y}
              r="5"
              fill="var(--brand-500)"
              stroke="var(--bg-card)"
              strokeWidth="2"
              pointerEvents="none"
            />
            <text
              x={Math.min(width - PAD.right, last.x - 4)}
              y={Math.max(13, last.y - 11)}
              textAnchor="end"
              fontSize="13"
              fontWeight="600"
              fill="var(--brand-600)"
              fontFamily="Bahnschrift, DIN Alternate, sans-serif"
              pointerEvents="none"
            >
              {pointLabel}
            </text>
          </>
        )}

        {hoverPoint && (
          <circle
            cx={hoverPoint.x}
            cy={hoverPoint.y}
            r={safeHover.index === coords.length - 1 ? 6 : 5}
            fill="var(--brand-500)"
            stroke="var(--bg-card)"
            strokeWidth="2"
            pointerEvents="none"
          />
        )}

        <g
          fontSize="12.5"
          fontWeight="500"
          fill="var(--ink-3)"
          fontFamily="Bahnschrift, DIN Alternate, sans-serif"
          pointerEvents="none"
        >
          {labelItems.map((item, index) => {
            const textAnchor = item.ratio === 0 ? 'start' : item.ratio === 1 ? 'end' : 'middle'
            return (
              <text
                key={`${item.text}-${index}`}
                x={PAD.left + innerW * item.ratio}
                y={height - 8}
                textAnchor={textAnchor}
                fill={item.isLast ? 'var(--brand-600)' : 'var(--ink-3)'}
              >
                {item.text}
              </text>
            )
          })}
        </g>

        <rect
          data-chart-overlay="monitor-trend"
          x={PAD.left - 12}
          y={PAD.top - 12}
          width={innerW + 24}
          height={innerH + 24}
          fill="transparent"
          pointerEvents="all"
        />
      </svg>

      {safeHover && hoverPoint && (
        <ChartTooltip
          x={safeHover.x}
          y={safeHover.y}
          title={fmtClock(hoverPoint.t)}
          rows={[
            {
              color: 'var(--brand-500)',
              label: valueLabel,
              value: formatValue(hoverPoint.value),
            },
          ]}
        />
      )}
    </div>
  )
}