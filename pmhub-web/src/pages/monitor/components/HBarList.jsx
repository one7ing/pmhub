import { useState } from 'react'
import ChartTooltip from './ChartTooltip'

/**
 * 横向条形 TOP 列表（队列水位 / 堆使用率）。
 * 每项两行：名称与数值一行、进度条一行，窄卡片下不会挤压标签。
 * items: [{ key, label, sub, percent, valueText, warn, title }]
 */
export default function HBarList({ items = [], emptyText = '暂无数据', fill = false, metricLabel = '当前值' }) {
  const [hover, setHover] = useState(null)

  if (!items.length) {
    return <div className="py-4 text-center text-xs text-ink-4">{emptyText}</div>
  }

  const hovered = hover ? items[hover.index] : null

  // 悬停条目时记录光标位置，提示浮层跟随鼠标
  const showHover = (index, event) => {
    setHover({ index, x: event.clientX, y: event.clientY })
  }
  const moveHover = (event) => {
    setHover((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : prev))
  }

  return (
    <div className={`flex flex-col gap-3 ${fill ? 'flex-1 justify-between' : ''}`} onMouseLeave={() => setHover(null)}>
      {items.map((item, index) => {
        const percent = Math.min(100, Math.max(0, Number(item.percent) || 0))
        const isHovered = hover?.index === index
        return (
          <div
            key={item.key}
            data-hbar-item={item.key}
            className="min-w-0 cursor-default"
            onMouseEnter={(event) => showHover(index, event)}
            onMouseMove={moveHover}
            onMouseLeave={() => setHover(null)}
          >
            <div className="flex items-baseline justify-between gap-2 text-[12.5px] leading-[18px]">
              <span
                className={`min-w-0 truncate transition-colors ${
                  isHovered ? 'font-medium text-ink-0' : 'text-ink-2'
                }`}
              >
                {item.label}
                {item.sub && <small className="ml-1 text-[11px] text-ink-3">{item.sub}</small>}
              </span>
              <b
                className={`shrink-0 font-num text-[13.5px] transition-colors ${
                  item.warn
                    ? 'font-bold text-warning'
                    : isHovered
                      ? 'font-semibold text-brand-600'
                      : 'font-semibold text-ink-0'
                }`}
              >
                {item.valueText}
              </b>
            </div>
            <span
              className="mt-1 block h-1.5 overflow-hidden rounded-[3px] bg-line-3 transition-shadow"
              style={{
                boxShadow: isHovered
                  ? `0 0 0 2px ${item.warn ? 'var(--warning-border)' : 'var(--brand-100)'}`
                  : '0 0 0 2px transparent',
              }}
            >
              <span
                className={`block h-full rounded-[3px] transition-[filter] ${
                  item.warn ? 'bg-warning' : 'bg-brand-500'
                }`}
                style={{ width: `${percent}%`, filter: isHovered ? 'brightness(0.92)' : undefined }}
              />
            </span>
          </div>
        )
      })}

      {hover && hovered && (
        <ChartTooltip
          x={hover.x}
          y={hover.y}
          title={hovered.title || hovered.label}
          rows={[
            {
              color: hovered.warn ? 'var(--warning)' : 'var(--brand-500)',
              label: metricLabel,
              value: hovered.valueText,
            },
          ]}
          footer={`当前状态：${hovered.warn ? '需关注' : '正常'}`}
        />
      )}
    </div>
  )
}