import { cn } from '@/lib/cn'

/**
 * 状态标签：浅底 + 细边 + 中等字重。
 * 颜色全部来自 index.css 的 .pm-tag-* 语义类，明暗主题自动切换，
 * 不再在组件内写死浅色 hex（暗色下会变成刺眼的亮块）。
 */
const TONES = {
  primary: 'pm-tag-primary',
  success: 'pm-tag-success',
  warning: 'pm-tag-warning',
  danger: 'pm-tag-danger',
  info: 'pm-tag-info',
  purple: 'pm-tag-purple',
  default: 'pm-tag-default',
}

// 兼容历史具名导出：圆点现在跟随标签文字色，这里仅保留语义映射。
const DOT_TONES = {
  primary: 'bg-brand-500',
  success: 'bg-success',
  warning: 'bg-warning',
  danger: 'bg-danger',
  info: 'bg-info',
  purple: 'bg-purple',
  default: 'bg-ink-4',
}

export default function Tag({ tone = 'default', dot, children, className, size = 'sm' }) {
  return (
    <span
      className={cn(
        'pm-tag',
        size === 'md' && 'h-6 px-2 text-[13px]',
        TONES[tone] || TONES.default,
        className
      )}
    >
      {dot && <span className="pm-tag-dot" />}
      <span className="truncate">{children}</span>
    </span>
  )
}

export { DOT_TONES }
