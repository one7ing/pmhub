import { useLayoutEffect, useRef } from 'react'

/**
 * 图表悬浮提示：固定定位跟随鼠标，自动避开视口边缘。
 * 仅做展示、不拦截鼠标事件，避免影响底层图表的命中检测。
 */
export default function ChartTooltip({ x, y, title, rows = [], footer }) {
  const ref = useRef(null)

  useLayoutEffect(() => {
    const el = ref.current
    if (!el) return
    // 默认落在光标右下方，再按提示实际尺寸修正，避免超出视口
    let left = x + 14
    let top = y + 14
    const rect = el.getBoundingClientRect()
    if (left + rect.width > window.innerWidth - 8) left = x - rect.width - 14
    if (top + rect.height > window.innerHeight - 8) top = y - rect.height - 14
    el.style.left = `${Math.max(8, left)}px`
    el.style.top = `${Math.max(8, top)}px`
  }, [x, y, title, rows, footer])

  if (x === null || x === undefined || y === null || y === undefined) return null

  return (
    <div
      ref={ref}
      data-chart-tooltip=""
      role="tooltip"
      style={{ position: 'fixed', left: x + 14, top: y + 14 }}
      className="pointer-events-none z-[1050] min-w-[148px] max-w-[230px] rounded-[6px] border border-line-2 bg-surface-card px-3 py-2 shadow-pop"
    >
      {title && (
        <div className="whitespace-nowrap text-xs font-semibold leading-[18px] text-ink-0">{title}</div>
      )}
      {rows.length > 0 && (
        <div className={`flex flex-col gap-1 ${title ? 'mt-1.5' : ''}`}>
          {rows.map((row, index) => (
            <span
              key={`${row.label || ''}-${index}`}
              className="flex items-center gap-1.5 whitespace-nowrap text-xs leading-[18px] text-ink-2"
            >
              {row.color && (
                <i className="h-1.5 w-1.5 shrink-0 rounded-full" style={{ background: row.color }} />
              )}
              <span>{row.label}</span>
              <b className="ml-auto pl-4 font-num text-xs font-bold text-ink-0">{row.value}</b>
            </span>
          ))}
        </div>
      )}
      {footer && (
        <div className="mt-1.5 border-t border-line-3 pt-1.5 text-[11px] leading-4 text-ink-3">
          {footer}
        </div>
      )}
    </div>
  )
}