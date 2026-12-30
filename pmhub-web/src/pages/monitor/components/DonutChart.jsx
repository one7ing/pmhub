import { useState } from 'react'
import ChartTooltip from './ChartTooltip'

const RADIUS = 46
const CIRCUMFERENCE = 2 * Math.PI * RADIUS

/**
 * 线程池状态环形图：正常 / 空闲 / 关注。
 * 图在左、图例在右纵向排列，中心数字展示线程池总数；窄卡片下仍能保留完整图例。
 * items: [{ key, label, value, color }]
 */
export default function DonutChart({ items = [], total, centerLabel = '业务线程池' }) {
  const [hover, setHover] = useState(null)
  const sum = items.reduce((acc, item) => acc + (Number(item.value) || 0), 0)
  const centerValue = total === undefined || total === null ? sum : total
  const activeItem = hover ? items.find((item) => (item.key || item.label) === hover.key) : null
  const activePercent =
    activeItem && sum > 0 ? ((Number(activeItem.value) || 0) / sum) * 100 : 0
  const centerNumber = activeItem ? Number(activeItem.value) || 0 : centerValue
  const centerText = activeItem ? activeItem.label : centerLabel
  let offset = 0

  // 悬停扇区或图例时记录光标位置，供提示浮层跟随
  const showHover = (item, event) => {
    setHover({ key: item.key || item.label, x: event.clientX, y: event.clientY })
  }
  const moveHover = (event) => {
    setHover((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : prev))
  }
  const clearHover = () => setHover(null)

  return (
    <div className="flex w-full items-center justify-center gap-2">
      <svg
        viewBox="0 0 120 120"
        className="h-[120px] w-[120px] shrink-0 2xl:h-[136px] 2xl:w-[136px]"
        aria-label="线程池状态分布"
      >
        <circle cx="60" cy="60" r={RADIUS} fill="none" stroke="var(--line-3)" strokeWidth="14" />
        {sum > 0 &&
          items.map((item) => {
            const value = Number(item.value) || 0
            if (value <= 0) return null
            const length = (value / sum) * CIRCUMFERENCE
            const dashOffset = -offset
            offset += length
            const itemKey = item.key || item.label
            const isActive = activeItem && hover?.key === itemKey
            const isDimmed = Boolean(activeItem) && !isActive
            return (
              <circle
                key={itemKey}
                data-pool-donut-part={itemKey}
                cx="60"
                cy="60"
                r={RADIUS}
                fill="none"
                stroke={item.color}
                strokeWidth={isActive ? 18 : 14}
                strokeDasharray={`${length} ${CIRCUMFERENCE - length}`}
                strokeDashoffset={dashOffset}
                opacity={isDimmed ? 0.25 : 1}
                transform="rotate(-90 60 60)"
                style={{ transition: 'stroke-width 140ms ease, opacity 140ms ease', cursor: 'default' }}
                onMouseEnter={(event) => showHover(item, event)}
                onMouseMove={moveHover}
                onMouseLeave={clearHover}
              />
            )
          })}
        <text
          x="60"
          y="56"
          textAnchor="middle"
          fontFamily="Bahnschrift, DIN Alternate, sans-serif"
          fontSize="27"
          fontWeight="700"
          fill={activeItem ? activeItem.color : 'var(--ink-0)'}
          pointerEvents="none"
        >
          {centerNumber}
        </text>
        <text x="60" y="75" textAnchor="middle" fontSize="12" fill="var(--ink-3)" pointerEvents="none">
          {centerText}
        </text>
      </svg>
      <div className="flex min-w-[80px] flex-col gap-2" onMouseLeave={clearHover}>
        {items.map((item) => {
          const itemKey = item.key || item.label
          const isActive = activeItem && hover?.key === itemKey
          return (
            <div
              key={itemKey}
              data-pool-donut-legend={itemKey}
              className={`-mx-1.5 flex cursor-default items-center gap-1.5 whitespace-nowrap rounded-[4px] px-1.5 text-xs transition-colors ${
                isActive ? 'bg-surface-hover text-ink-0' : 'text-ink-2'
              }`}
              onMouseEnter={(event) => showHover(item, event)}
              onMouseMove={moveHover}
              onMouseLeave={clearHover}
            >
              <i
                className="h-[7px] w-[7px] shrink-0 rounded-full transition-transform"
                style={{ background: item.color, transform: isActive ? 'scale(1.35)' : undefined }}
              />
              <span>{item.label}</span>
              <b className="ml-auto pl-2 font-num text-sm font-bold text-ink-1">
                {Number(item.value) || 0}
              </b>
            </div>
          )
        })}
      </div>

      {hover && activeItem && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={`线程池状态 · ${activeItem.label}`}
          rows={[
            {
              color: activeItem.color,
              label: '线程池数量',
              value: `${Number(activeItem.value) || 0} 个`,
            },
          ]}
          footer={`占全部线程池 ${Number(activePercent.toFixed(1))}%`}
        />
      )}
    </div>
  )
}