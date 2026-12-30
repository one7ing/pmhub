import { cn } from '@/lib/cn'

export default function Progress({ value = 0, size = 'md', tone, showLabel, className, width }) {
  const pct = Math.max(0, Math.min(100, Number(value) || 0))
  const color =
    tone === 'danger'
      ? 'bg-danger'
      : tone === 'warning'
        ? 'bg-warning'
        : tone === 'success'
          ? 'bg-success'
          : 'bg-brand-500'
  const h = size === 'sm' ? 'h-1' : size === 'lg' ? 'h-2' : 'h-1.5'

  return (
    <div className={cn('flex items-center gap-2', className)}>
      <div className={cn('overflow-hidden rounded-full bg-line-2', h)} style={{ width: width ?? '100%' }}>
        <div
          className={cn('h-full rounded-full transition-[width] duration-500 ease-standard', color)}
          style={{ width: `${pct}%` }}
        />
      </div>
      {showLabel && (
        <span className="w-9 shrink-0 text-right text-xs tabular-nums text-ink-3">{pct}%</span>
      )}
    </div>
  )
}
