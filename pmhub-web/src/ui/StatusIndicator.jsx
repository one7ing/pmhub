import { cn } from '@/lib/cn'
import { APPLY_STATUS, RUN_STAGE } from '@/lib/constants'

/**
 * 执行态（项目 / 工作项）：实心圆形图标 + 文案，无底色胶囊。
 * 颜色与图形语义对齐 ONES「最近运行状态」：成功 ✓、失败 ✕、未运行 →、已取消 −、运行中 ◎。
 */
const KIND_META = {
  success: { color: '#12a150' },
  danger: { color: '#f04438' },
  idle: { color: '#98a2b3' },
  warning: { color: '#f5a000' },
  running: { color: '#2b7fff' },
}

function StatusGlyph({ kind, size }) {
  const color = (KIND_META[kind] || KIND_META.idle).color
  return (
    <svg width={size} height={size} viewBox="0 0 16 16" aria-hidden="true" className="shrink-0">
      <circle cx="8" cy="8" r="8" fill={color} />
      {kind === 'success' && (
        <path
          d="M4.6 8.2 7 10.5l4.4-4.8"
          fill="none"
          stroke="#fff"
          strokeWidth="1.7"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      )}
      {kind === 'danger' && (
        <path
          d="M5.6 5.6l4.8 4.8M10.4 5.6l-4.8 4.8"
          fill="none"
          stroke="#fff"
          strokeWidth="1.7"
          strokeLinecap="round"
        />
      )}
      {kind === 'warning' && (
        <path d="M4.8 8h6.4" fill="none" stroke="#fff" strokeWidth="1.7" strokeLinecap="round" />
      )}
      {kind === 'idle' && (
        <path
          d="M4.4 8h6.4M8.2 5.2 11 8l-2.8 2.8"
          fill="none"
          stroke="#fff"
          strokeWidth="1.5"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      )}
      {kind === 'running' && (
        <>
          <circle cx="8" cy="8" r="3.2" fill="#fff" />
          <circle cx="8" cy="8" r="1.3" fill={color} />
        </>
      )}
    </svg>
  )
}

export default function StatusIndicator({ kind = 'idle', size = 14, children, className }) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap text-[13px] leading-5 text-ink-2',
        className
      )}
    >
      <StatusGlyph kind={kind} size={size} />
      <span>{children}</span>
    </span>
  )
}

/** 项目执行阶段：进行中（蓝 ◎）/ 已结项（绿 ✓）/ 已终止（红 ✕） */
export function ProjectStatus({ runStage, label, className }) {
  const stage = Number(runStage)
  const meta = RUN_STAGE[stage] || RUN_STAGE[1]
  const kind = stage === 3 ? 'success' : stage === 9 ? 'danger' : 'running'
  return (
    <StatusIndicator kind={kind} className={className}>
      {label || meta.label}
    </StatusIndicator>
  )
}

/**
 * 审批状态：白底描边胶囊 + 同色文字（仅审批状态使用该样式）。
 * 草稿/已撤回（灰）、审批中（橙）、已通过（绿）、已驳回（红）。
 */
const PILL_COLOR = {
  gray: '#667085',
  amber: '#f5a000',
  green: '#12a150',
  red: '#f04438',
}

export function ApprovalStatus({ statusName, status, className }) {
  const label = statusName || APPLY_STATUS[status]?.label || '草稿'
  const color =
    label === '已通过'
      ? PILL_COLOR.green
      : label === '已驳回'
        ? PILL_COLOR.red
        : label === '审批中'
          ? PILL_COLOR.amber
          : PILL_COLOR.gray
  return (
    <span
      className={cn(
        // 紧凑尺寸与其他页面的实心圆状态图标（14px 图标 + 13px 文案，20px 行高）保持一致
        'inline-flex h-5 items-center whitespace-nowrap rounded-full border bg-surface-card px-1.5 text-xs font-normal leading-none',
        className
      )}
      style={{ borderColor: color, color }}
    >
      {label}
    </span>
  )
}