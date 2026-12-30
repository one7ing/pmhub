import { Inbox, SearchX, Loader2 } from 'lucide-react'
import { cn } from '@/lib/cn'

export default function Empty({
  text = '暂无数据',
  description,
  icon: Icon = Inbox,
  className,
  action,
  compact,
}) {
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center text-center',
        compact ? 'py-6' : 'py-10',
        className
      )}
    >
      <Icon size={24} strokeWidth={1.5} className="mb-2 text-ink-4" />
      <p className="text-sm text-ink-2">{text}</p>
      {description && <p className="mt-1 max-w-sm text-xs leading-5 text-ink-3">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}

export function NoResult({ text = '没有找到匹配的结果' }) {
  return <Empty icon={SearchX} text={text} compact />
}

export function Loading({ text = '加载中…', className }) {
  return (
    <div className={cn('flex items-center justify-center gap-2 py-12 text-sm text-ink-4', className)}>
      <Loader2 size={16} className="animate-spin text-brand-500" />
      {text}
    </div>
  )
}

export function Skeleton({ className }) {
  return (
    <div className={cn('relative overflow-hidden rounded bg-surface-page', className)}>
      <div className="absolute inset-0 -translate-x-full animate-shimmer bg-gradient-to-r from-transparent via-white/60 to-transparent" />
    </div>
  )
}

/**
 * 页面级骨架：懒加载切换时用它占位，尺寸与真实页面一致，
 * 避免 fallback 只有一行小字导致页面高度塌陷、白底闪一下。
 */
export function PageSkeleton() {
  return (
    <div className="mx-auto w-full px-6 py-6 pb-6" style={{ maxWidth: 1440 }}>
      <div className="pm-panel min-h-[calc(100vh-104px)]">
        <div className="flex items-center justify-between py-1">
          <Skeleton className="h-6 w-[168px]" />
          <Skeleton className="h-9 w-[104px] rounded-[6px]" />
        </div>
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="pm-card px-5 py-4">
              <Skeleton className="h-3 w-16" />
              <Skeleton className="mt-2.5 h-6 w-24" />
            </div>
          ))}
        </div>
        <div className="pm-card overflow-hidden">
          <div className="h-10 border-b border-line-2 bg-surface-subtle" />
          {Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className="flex items-center gap-4 border-b border-line-3 px-4 last:border-b-0" style={{ height: 44 }}>
              <Skeleton className="h-4 w-1/4" />
              <Skeleton className="h-4 w-1/6" />
              <Skeleton className="h-4 w-1/5" />
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}
