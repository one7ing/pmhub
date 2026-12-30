import { useEffect, useId, useRef, useState } from 'react'
import { cn } from '@/lib/cn'

const PALETTE = ['#409eff', '#67c23a', '#e6a23c', '#7b61ff', '#f56c6c', '#909399']
const GRID = 'var(--line-3)'
const AXIS = 'var(--ink-4)'

const n = (v) => Number(v || 0)
const safeMax = (rows, key) => Math.max(1, ...rows.map((r) => n(r[key])))
const dataKey = (data, key) => data.map((d) => String(d[key])).join('|')

/**
 * 数据变化时重新播放一次生成动画，避免切项目/年度后图表突然跳变。
 * 首次拿到数据（空 → 有数据）不做入场动画：每次切页面图表都从 0 长出来，
 * 观感上就是整页闪一下，所以首屏直接呈现终态，只有页内切换才播动画。
 */
function useChartAnimation(data, key) {
  const curKey = dataKey(data, key)
  const prevKey = useRef(curKey)
  const [ready, setReady] = useState(true)
  useEffect(() => {
    if (prevKey.current === curKey) return undefined
    // 上一次没有数据（首屏加载完成），直接显示终态
    if (!prevKey.current || !curKey) {
      prevKey.current = curKey
      setReady(true)
      return undefined
    }
    prevKey.current = curKey
    setReady(false)
    const id = requestAnimationFrame(() => setReady(true))
    return () => cancelAnimationFrame(id)
  }, [curKey])
  return ready
}

function HoverTip({ item, valueKey = 'value', suffix = '' }) {
  if (!item) return null
  return (
    <div className="pointer-events-none absolute right-2 top-1 rounded border border-line-2 bg-surface-card/95 px-2 py-1 text-2xs shadow-pop">
      <span className="text-ink-3">{item.name}</span>
      <span className="ml-2 font-medium tabular-nums text-ink-1">{item[valueKey]}{suffix}</span>
    </div>
  )
}

/** 纵向柱状图：用于状态、部门等离散分类对比 */
export function BarChart({ data = [], labelKey = 'name', valueKey = 'value', height = 220, className }) {
  const [hover, setHover] = useState(null)
  const ready = useChartAnimation(data, valueKey)
  if (!data.length) return <ChartEmpty height={height} />
  const W = 640
  const H = height
  const m = { top: 18, right: 14, bottom: 34, left: 34 }
  const innerW = W - m.left - m.right
  const innerH = H - m.top - m.bottom
  const max = safeMax(data, valueKey)
  const step = Math.max(1, Math.ceil(max / 4))
  const top = step * 4
  const band = innerW / data.length
  const barW = Math.min(42, band * 0.46)
  const base = m.top + innerH

  return (
    <div className={cn('relative', className)}>
      <svg viewBox={`0 0 ${W} ${H}`} className="block w-full" role="img" aria-label="柱状统计图">
        {[0, 1, 2, 3, 4].map((i) => {
          const y = m.top + (innerH * i) / 4
          return (
            <g key={i}>
              <line x1={m.left} x2={W - m.right} y1={y} y2={y} stroke={GRID} strokeWidth="1" />
              <text x={m.left - 8} y={y + 3.5} textAnchor="end" fontSize="10" fill={AXIS}>{top - step * i}</text>
            </g>
          )
        })}
        <g style={{ transform: ready ? 'translateY(0)' : `translateY(${innerH}px)`, opacity: ready ? 1 : 0, transition: 'transform .65s cubic-bezier(.2,.8,.2,1), opacity .4s ease' }}>
          {data.map((r, i) => {
            const v = n(r[valueKey])
            const h = (v / top) * innerH
            const x = m.left + band * i + (band - barW) / 2
            const y = base - h
            return (
              <g key={`${r[labelKey]}-${i}`}>
                <rect x={x} y={y} width={barW} height={Math.max(1, h)} rx="2" fill={PALETTE[i % PALETTE.length]} opacity={hover && hover.i !== i ? 0.55 : 1} style={{ transition: 'opacity .2s' }} />
                {v > 0 && <text x={x + barW / 2} y={y - 6} textAnchor="middle" fontSize="11" fontWeight="600" fill="var(--ink-1)">{v}</text>}
              </g>
            )
          })}
        </g>
        {data.map((r, i) => (
          <rect
            key={`hit-${i}`}
            x={m.left + band * i}
            y={m.top}
            width={band}
            height={innerH}
            fill="transparent"
            onMouseEnter={() => setHover({ ...r, i })}
            onMouseLeave={() => setHover(null)}
          />
        ))}
        {data.map((r, i) => (
          <text key={`label-${i}`} x={m.left + band * i + band / 2} y={H - 11} textAnchor="middle" fontSize="11" fill="var(--ink-3)">{r[labelKey]}</text>
        ))}
      </svg>
      <HoverTip item={hover} valueKey={valueKey} />
    </div>
  )
}

/** 环形图：用于占比、分档类数据 */
export function DonutChart({ data = [], labelKey = 'name', valueKey = 'value', height = 220, centerLabel = '合计' }) {
  const [hover, setHover] = useState(null)
  const ready = useChartAnimation(data, valueKey)
  const total = data.reduce((s, r) => s + n(r[valueKey]), 0)
  if (!data.length || !total) return <ChartEmpty height={height} />

  const r = 62
  const c = 2 * Math.PI * r
  let offset = 0

  return (
    <div className="relative flex items-center gap-5" style={{ minHeight: height }}>
      <svg
        viewBox="0 0 180 180"
        className="h-[180px] w-[180px] shrink-0"
        role="img"
        aria-label="环形统计图"
        style={{ transform: ready ? 'scale(1)' : 'scale(.84)', opacity: ready ? 1 : 0, transition: 'transform .55s cubic-bezier(.2,.8,.2,1), opacity .35s ease' }}
      >
        <circle cx="90" cy="90" r={r} fill="none" stroke="var(--line-3)" strokeWidth="16" />
        {data.map((d, i) => {
          const v = n(d[valueKey])
          if (!v) return null
          const len = (v / total) * c
          const dash = `${ready ? len : 0} ${c - (ready ? len : 0)}`
          const el = (
            <circle
              key={`${d[labelKey]}-${i}`}
              cx="90"
              cy="90"
              r={r}
              fill="none"
              stroke={PALETTE[i % PALETTE.length]}
              strokeWidth={hover?.i === i ? 20 : 16}
              strokeDasharray={dash}
              strokeDashoffset={ready ? -offset : 0}
              transform="rotate(-90 90 90)"
              style={{ transition: 'stroke-width .2s, stroke-dasharray .8s ease, stroke-dashoffset .8s ease' }}
              onMouseEnter={() => setHover({ ...d, i })}
              onMouseLeave={() => setHover(null)}
            />
          )
          offset += len
          return el
        })}
      </svg>
      <div className="min-w-0 flex-1 space-y-2">
        {data.map((d, i) => (
          <div
            key={`${d[labelKey]}-${i}`}
            className="flex cursor-default items-center gap-2 rounded px-1 py-0.5 text-xs transition-colors hover:bg-surface-hover"
            onMouseEnter={() => setHover({ ...d, i })}
            onMouseLeave={() => setHover(null)}
          >
            <span className="h-2 w-2 shrink-0 rounded-sm" style={{ background: PALETTE[i % PALETTE.length] }} />
            <span className="min-w-0 flex-1 truncate text-ink-3">{d[labelKey]}</span>
            <span className="tabular-nums text-ink-1">{d[valueKey]}</span>
            <span className="w-10 text-right tabular-nums text-ink-4">{total ? `${Math.round((n(d[valueKey]) / total) * 100)}%` : '0%'}</span>
          </div>
        ))}
      </div>
      <HoverTip item={hover} valueKey={valueKey} />
    </div>
  )
}

/** 折线图：用于时间趋势，带面积渐变、节点与悬浮提示 */
export function LineChart({ data = [], labelKey = 'name', valueKey = 'value', height = 220, className }) {
  const uid = useId().replace(/:/g, '')
  const [hover, setHover] = useState(null)
  const ready = useChartAnimation(data, valueKey)
  if (!data.length) return <ChartEmpty height={height} />
  const W = 640
  const H = height
  const m = { top: 18, right: 18, bottom: 32, left: 34 }
  const innerW = W - m.left - m.right
  const innerH = H - m.top - m.bottom
  const max = safeMax(data, valueKey)
  const step = Math.max(1, Math.ceil(max / 4))
  const top = step * 4
  const px = (i) => m.left + (data.length === 1 ? innerW / 2 : (innerW * i) / (data.length - 1))
  const py = (v) => m.top + innerH - (n(v) / top) * innerH
  const line = data.map((d, i) => `${i ? 'L' : 'M'}${px(i)},${py(d[valueKey])}`).join(' ')
  const area = `${line} L${px(data.length - 1)},${m.top + innerH} L${px(0)},${m.top + innerH} Z`
  const showLabel = (i) => data.length <= 7 || i % Math.ceil(data.length / 6) === 0 || i === data.length - 1

  return (
    <div className={cn('relative', className)}>
      <svg viewBox={`0 0 ${W} ${H}`} className="block w-full" role="img" aria-label="折线统计图">
        <defs>
          <linearGradient id={`area-${uid}`} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#409eff" stopOpacity="0.18" />
            <stop offset="100%" stopColor="#409eff" stopOpacity="0" />
          </linearGradient>
        </defs>
        {[0, 1, 2, 3, 4].map((i) => {
          const y = m.top + (innerH * i) / 4
          return (
            <g key={i}>
              <line x1={m.left} x2={W - m.right} y1={y} y2={y} stroke={GRID} strokeWidth="1" />
              <text x={m.left - 8} y={y + 3.5} textAnchor="end" fontSize="10" fill={AXIS}>{top - step * i}</text>
            </g>
          )
        })}
        <path d={area} fill={`url(#area-${uid})`} style={{ opacity: ready ? 1 : 0, transition: 'opacity .6s ease .1s' }} />
        <path
          d={line}
          fill="none"
          stroke="#409eff"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
          pathLength="1"
          strokeDasharray="1"
          strokeDashoffset={ready ? 0 : 1}
          style={{ transition: 'stroke-dashoffset .85s cubic-bezier(.2,.8,.2,1)' }}
        />
        {data.map((d, i) => (
          <g key={`${d[labelKey]}-${i}`}>
            <circle cx={px(i)} cy={py(d[valueKey])} r={hover?.i === i ? 5 : 3.2} fill="var(--bg-card)" stroke="#409eff" strokeWidth="2" style={{ transition: 'r .2s' }} />
            <circle
              cx={px(i)}
              cy={py(d[valueKey])}
              r="10"
              fill="transparent"
              onMouseEnter={() => setHover({ ...d, i })}
              onMouseLeave={() => setHover(null)}
            />
            {showLabel(i) && <text x={px(i)} y={H - 10} textAnchor="middle" fontSize="10" fill="var(--ink-3)">{d[labelKey]}</text>}
          </g>
        ))}
      </svg>
      <HoverTip item={hover} valueKey={valueKey} />
    </div>
  )
}

export function ChartEmpty({ height = 220 }) {
  return <div className="flex items-center justify-center text-xs text-ink-4" style={{ height }}>暂无数据</div>
}
