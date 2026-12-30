import { cn } from '@/lib/cn'

/**
 * 页面容器：浅灰隔断 + 一整块白色内容面板。
 * 全站页面统一最大宽度（PAGE_MAX_WIDTH），避免不同页面宽度不一致，
 * 切换页面时白色面板忽宽忽窄造成的跳动/闪屏。
 */
export const PAGE_MAX_WIDTH = '1440px'

export function Page({ children, className, width = PAGE_MAX_WIDTH, padded = true }) {
  return (
    <div
      className={cn('mx-auto w-full px-5 py-4', padded && 'pb-5', className)}
      style={width === 'auto' ? undefined : { maxWidth: width }}
    >
      <div className="pm-panel flex flex-col gap-4">{children}</div>
    </div>
  )
}

/** 页面标题区：20px/600 标题 + 13px 说明；页签作为第二行 */
export function PageHeader({ title, description, extra, className, back, tabs }) {
  return (
    <div className={cn('flex flex-col gap-2.5', className)}>
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            {back}
            <h1 className="truncate text-[20px] font-semibold leading-7 text-ink-0">{title}</h1>
          </div>
          {description && <p className="mt-1 text-[13px] leading-5 text-ink-3">{description}</p>}
        </div>
        {extra && <div className="flex shrink-0 flex-wrap items-center justify-end gap-2">{extra}</div>}
      </div>
      {tabs && <div className="min-w-0">{tabs}</div>}
    </div>
  )
}

/** 白色卡片区块 */
export function Section({ title, description, extra, children, className, bodyClassName, bordered = true }) {
  return (
    <section className={cn('pm-card', bordered ? '' : 'border-transparent', className)}>
      {(title || extra) && (
        <div className="flex items-center justify-between gap-3 border-b border-line-2 px-4 py-3">
          <div className="flex min-w-0 items-baseline gap-2">
            {title && <h3 className="truncate text-[14px] font-semibold leading-5 text-ink-0">{title}</h3>}
            {description && <span className="truncate text-xs text-ink-3">{description}</span>}
          </div>
          {extra && <div className="flex shrink-0 items-center gap-2">{extra}</div>}
        </div>
      )}
      <div className={cn('p-4', bodyClassName)}>{children}</div>
    </section>
  )
}

/** 工具栏卡片：按钮 / 筛选 / 搜索 */
export function Toolbar({ children, className }) {
  return (
    <div className={cn('pm-card flex flex-wrap items-center gap-2.5 px-4 py-2.5', className)}>
      {children}
    </div>
  )
}

/** 表单行：按需求不再渲染字段下方说明文字（hint），仅保留校验错误 */
export function Field({ label, required, children, error, className, labelWidth = 88, vertical }) {
  if (vertical) {
    return (
      <div className={cn('mb-4', className)}>
        <label className="mb-1.5 flex items-center gap-1 text-[13px] font-medium leading-5 text-ink-2">
          {required && <span className="text-danger">*</span>}
          {label}
        </label>
        {children}
        {error && <p className="mt-1 text-xs text-danger">{error}</p>}
      </div>
    )
  }
  return (
    <div className={cn('mb-4 flex items-start gap-3', className)}>
      <label
        className="flex shrink-0 items-center justify-end gap-1 pt-[7px] text-[13px] font-medium leading-5 text-ink-2"
        style={{ width: labelWidth }}
      >
        {required && <span className="text-danger">*</span>}
        {label}
      </label>
      <div className="min-w-0 flex-1">
        {children}
        {error && <p className="mt-1 text-xs text-danger">{error}</p>}
      </div>
    </div>
  )
}

export function Tip({ children, className, tone = 'info' }) {
  const tones = {
    info: 'border-brand-500',
    warning: 'border-warning',
    danger: 'border-danger',
  }
  return (
    <div
      className={cn(
        'rounded-[8px] border border-line-2 border-l-[3px] bg-surface-card px-4 py-3 text-[13px] leading-6 text-ink-1',
        tones[tone],
        className
      )}
    >
      {children}
    </div>
  )
}

/** 键值展示 */
export function DescList({ items = [], columns = 1, className }) {
  return (
    <div className={cn('grid gap-x-8 gap-y-0', columns === 2 && 'grid-cols-2', className)}>
      {items.map((it) => (
        <div key={it.label} className="flex min-h-[38px] items-start gap-3 py-2">
          <span className="w-[88px] shrink-0 text-[13px] leading-6 text-ink-3">{it.label}</span>
          <span className="min-w-0 flex-1 text-sm leading-6 text-ink-1">{it.value ?? '—'}</span>
        </div>
      ))}
    </div>
  )
}
