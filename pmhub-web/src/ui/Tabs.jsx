import { cn } from '@/lib/cn'

/** 下划线式页签（内容区顶部切换） */
export function Tabs({ items = [], value, onChange, className, itemClassName, bordered = true }) {
  return (
    <div className={cn('flex items-center gap-7', bordered && 'border-b border-line-3', className)}>
      {items.map((it) => (
        <button
          key={it.key}
          onClick={() => onChange?.(it.key)}
          className={cn('pm-tab', itemClassName, value === it.key && 'pm-tab-active')}
        >
          {it.icon && <it.icon size={14} className="mr-1.5" />}
          {it.label}
          {it.count !== undefined && it.count !== null && (
            <span
              className={cn(
                'ml-1 rounded-[4px] px-1 text-2xs tabular-nums',
                value === it.key ? 'bg-brand-50 text-brand-500' : 'bg-surface-hover text-ink-3'
              )}
            >
              {it.count}
            </span>
          )}
        </button>
      ))}
    </div>
  )
}

/** 分段控件（表格 / 卡片 / 看板切换） */
export function Segmented({ options = [], value, onChange, size = 'md', className }) {
  return (
    <div className={cn('inline-flex items-center rounded-[5px] border border-line-2 bg-surface-header p-[2px]', className)}>
      {options.map((o) => {
        const active = value === o.value
        return (
          <button
            key={o.value}
            onClick={() => onChange?.(o.value)}
            title={o.title || o.label}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-[4px] font-medium transition-colors duration-150',
              size === 'sm' ? 'h-6 px-2 text-xs' : 'h-7 px-2.5 text-xs',
              active
                ? 'bg-brand-500 text-white'
                : 'text-[#5b6a80] hover:text-ink-1'
            )}
          >
            {o.icon && <o.icon size={14} strokeWidth={1.9} />}
            {o.label}
          </button>
        )
      })}
    </div>
  )
}

/** 顶部应用标签（应用中心 / 项目管理 …） */
export function TopTabs({ items = [], value, onChange }) {
  return (
    <div className="flex h-full items-stretch">
      {items.map((it) => {
        const active = value === it.key
        return (
          <button
            key={it.key}
            onClick={() => onChange?.(it.key)}
            className={cn(
              'relative flex items-center px-3.5 text-base transition-colors',
              active ? 'font-medium text-ink-1' : 'text-ink-3 hover:text-ink-1'
            )}
          >
            {it.label}
            {active && <span className="absolute bottom-0 left-3.5 right-3.5 h-0.5 rounded-t bg-brand-500" />}
          </button>
        )
      })}
    </div>
  )
}
