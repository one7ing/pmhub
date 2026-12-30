import { cn } from '@/lib/cn'

/**
 * 对标 ONES 的紧凑列表骨架（仅用于项目管理改造后的列表页）：
 * 页头 + 视图 Tabs + 工具条 + 单卡表格 + 分页。其他应用继续使用 Page/PageHeader。
 */
export function ListView({ title, description, extra, children, className }) {
  return (
    <div className="min-h-full bg-surface-page">
      <div className={cn('mx-auto w-full max-w-[1440px] px-6 py-5', className)}>
        <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <h1 className="text-[20px] font-semibold leading-7 tracking-[-0.01em] text-ink-0">{title}</h1>
            {description && <p className="mt-1 text-[13px] leading-5 text-ink-3">{description}</p>}
          </div>
          {extra && <div className="flex shrink-0 flex-wrap items-center gap-2">{extra}</div>}
        </div>
        {children}
      </div>
    </div>
  )
}

/** 视图页签：文字 + 计数 + 底部高亮条，放在列表卡片头部左侧 */
export function ViewTabs({ items = [], value, onChange, className }) {
  return (
    <div className={cn('flex flex-wrap items-center', className)}>
      {items.map((it) => {
        const active = value === it.key
        return (
          <button
            key={it.key}
            type="button"
            onClick={() => onChange?.(it.key)}
            className={cn(
              'relative flex h-11 items-center gap-1.5 px-3.5 text-[14px] transition-colors',
              active ? 'font-semibold text-brand-600' : 'text-ink-2 hover:text-ink-0'
            )}
          >
            {it.label}
            {it.count !== undefined && it.count !== null && (
              <span className={cn('text-2xs tabular-nums', active ? 'text-brand-500' : 'text-ink-4')}>
                {Number(it.count)}
              </span>
            )}
            {active && <span className="absolute inset-x-2.5 bottom-0 h-[2px] rounded-full bg-brand-500" />}
          </button>
        )
      })}
    </div>
  )
}

/** 列表顶部 KPI 指标条：label + 主数值 + 补充说明，可选色调 */
export function KpiStrip({ items = [], columns = 4, className }) {
  const colClass = {
    3: 'sm:grid-cols-3',
    4: 'sm:grid-cols-2 lg:grid-cols-4',
    5: 'sm:grid-cols-2 lg:grid-cols-5',
    6: 'grid-cols-3 lg:grid-cols-6',
  }[columns] || 'sm:grid-cols-2 lg:grid-cols-4'
  return (
    <div className={cn('grid grid-cols-2 gap-3', colClass, className)}>
      {items.map((k) => (
        <div key={k.label} className="pm-card px-4 py-3.5">
          <p className="text-[13px] text-ink-3">{k.label}</p>
          <p
            className={cn(
              'mt-1 truncate font-num text-[26px] font-semibold tabular-nums leading-9',
              k.tone || 'text-ink-1'
            )}
            title={String(k.value ?? '')}
          >
            {k.value}
          </p>
          {k.sub && <p className="mt-0.5 truncate text-2xs text-ink-4">{k.sub}</p>}
        </div>
      ))}
    </div>
  )
}

import { forwardRef } from 'react'
/** 紧凑工具条按钮（搜索框右侧的一排 32px 小按钮）；forwardRef 以便作为 Headless UI MenuButton 触发器 */
export const ToolButton = forwardRef(function ToolButton({ active, className, children, ...rest }, ref) {
  return (
    <button
      ref={ref}
      type="button"
      className={cn(
        'inline-flex h-8 items-center gap-1 rounded-[6px] border px-2.5 text-xs transition-colors',
        active
          ? 'border-brand-300 bg-brand-50 text-brand-600'
          : 'border-line-1 bg-surface-card text-ink-2 hover:border-brand-400 hover:text-brand-600',
        className
      )}
      {...rest}
    >
      {children}
    </button>
  )
})