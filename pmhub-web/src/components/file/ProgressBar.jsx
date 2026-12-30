import { cn } from '@/lib/cn'

/**
 * 通用进度条：支持确定百分比与不确定（服务端未返回 Content-Length）两种模式。
 * 样式与系统既有 Progress 保持一致，供任务中心、上传、下载复用。
 */
export default function ProgressBar({
  percent = 0,
  indeterminate = false,
  tone = 'brand',
  size = 'md',
  showLabel = false,
  className,
  labelClassName,
}) {
  const pct = Math.max(0, Math.min(100, Number(percent) || 0))
  const color =
    tone === 'success'
      ? 'bg-success'
      : tone === 'danger'
        ? 'bg-danger'
        : tone === 'warning'
          ? 'bg-warning'
          : 'bg-brand-500'
  const h = size === 'sm' ? 'h-1' : size === 'lg' ? 'h-2' : 'h-1.5'

  return (
    <div className={cn('flex items-center gap-2', className)}>
      <div className={cn('relative w-full overflow-hidden rounded-full bg-line-2', h)}>
        {indeterminate ? (
          <div className={cn('h-full w-2/5 animate-pulse rounded-full', color)} />
        ) : (
          <div
            className={cn('h-full rounded-full transition-[width] duration-300 ease-standard', color)}
            style={{ width: `${pct}%` }}
          />
        )}
      </div>
      {showLabel && (
        <span className={cn('w-10 shrink-0 text-right text-xs tabular-nums text-ink-3', labelClassName)}>
          {indeterminate ? '处理中' : `${pct}%`}
        </span>
      )}
    </div>
  )
}