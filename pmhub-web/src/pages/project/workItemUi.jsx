import { Flag } from 'lucide-react'
import { Avatar } from '@/ui'
import EntityIcon from '@/ui/EntityIcon'
import StatusIndicator from '@/ui/StatusIndicator'
import { priorityOf, statusOf, workItemTypeOf } from '@/lib/constants'
import { cn } from '@/lib/cn'

/** 工作项类型实体图标：需求橙底灯泡、任务蓝底清单、缺陷红底代码符号（对标 ONES） */
const TYPE_ICON = {
  REQUIREMENT: { icon: 'requirement', tone: 'orange' },
  TASK: { icon: 'task', tone: 'blue' },
  BUG: { icon: 'defect', tone: 'red' },
}

const STATUS_KIND = {
  0: 'idle',
  1: 'running',
  2: 'success',
  3: 'running',
  4: 'warning',
}

/** 工作项类型实体图标：需求 / 任务 / 缺陷用真实实心图形与色块区分 */
export function WorkItemTypeIcon({ type = 'TASK', size = 20, className }) {
  const key = TYPE_ICON[type] ? type : 'TASK'
  const meta = TYPE_ICON[key]
  return (
    <EntityIcon
      icon={meta.icon}
      tone={meta.tone}
      size={size}
      radius={Math.max(4, Math.round(size * 0.24))}
      className={className}
      title={workItemTypeOf(type).label}
    />
  )
}

/** 工作项类型文字标识 */
export function WorkItemTypeBadge({ type = 'TASK', showIcon = true, className }) {
  const key = TYPE_ICON[type] ? type : 'TASK'
  return (
    <span className={cn('inline-flex items-center gap-1.5 text-xs font-medium text-ink-1', className)}>
      {showIcon && <WorkItemTypeIcon type={key} size={18} />}
      {workItemTypeOf(key).label}
    </span>
  )
}

/** 状态展示：圆形图标 + 文案 */
export function StatusBadge({ status, className }) {
  const key = Number(status)
  const st = statusOf(key)
  return (
    <StatusIndicator kind={STATUS_KIND[key] || 'idle'} className={className}>
      {st.label}
    </StatusIndicator>
  )
}

/** 优先级：小旗子 + 文案，颜色跟随优先级 */
export function PriorityBadge({ value, className }) {
  const p = priorityOf(Number(value))
  return (
    <span className={cn('inline-flex items-center gap-1 text-xs', className)} style={{ color: p.color }}>
      <Flag size={13} strokeWidth={2} />
      {p.label}
    </span>
  )
}

/** 负责人：首字头像 + 姓名 */
export function UserCell({ name, size = 20, className, emptyText = '未指派' }) {
  if (!name) return <span className={cn('text-xs text-ink-4', className)}>{emptyText}</span>
  return (
    <span className={cn('inline-flex min-w-0 items-center gap-1.5', className)}>
      <Avatar name={name} size={size} />
      <span className="truncate text-xs text-ink-1">{name}</span>
    </span>
  )
}