import {
  ListChecks,
  FileText,
  Users,
  ShieldCheck,
  History,
  FolderKanban,
} from 'lucide-react'
import Avatar from './Avatar'
import Empty from './Empty'
import { cn } from '@/lib/cn'
import { fmtDateTime, fromNow } from '@/lib/format'
import { getActivityAction, getActivityCategory, getActivityChanges, getActivityDetail } from '@/lib/activity'

const CATEGORY_META = {
  task: { icon: ListChecks, className: 'bg-brand-50 text-brand-600' },
  file: { icon: FileText, className: 'bg-info-bg text-info-fg' },
  member: { icon: Users, className: 'bg-purple-bg text-purple-fg' },
  approval: { icon: ShieldCheck, className: 'bg-success-bg text-success-fg' },
  change: { icon: History, className: 'bg-warning-bg text-warning-fg' },
  project: { icon: FolderKanban, className: 'bg-surface-active text-ink-3' },
}

function ActivityAvatar({ log, compact }) {
  const category = getActivityCategory(log)
  const meta = CATEGORY_META[category] || CATEGORY_META.project
  const Icon = meta.icon
  const size = compact ? 26 : 34

  return (
    <div className="relative shrink-0">
      <Avatar name={log.operator || '系统'} size={size} />
      {!compact && (
        <span
          className={cn(
            'absolute -bottom-1 -right-1 flex h-[18px] w-[18px] items-center justify-center rounded-full border-2 border-surface-card',
            meta.className
          )}
        >
          <Icon size={10} strokeWidth={2.4} />
        </span>
      )}
    </div>
  )
}

export default function ActivityFeed({
  items = [],
  compact = false,
  emptyText = '暂无动态',
  emptyDescription,
  className,
}) {
  if (!items.length) {
    return <Empty compact={compact} text={emptyText} description={emptyDescription} />
  }

  return (
    <ol className={cn(compact ? 'space-y-3' : 'space-y-0', className)}>
      {items.map((log, index) => {
        const action = getActivityAction(log) || '记录了一条项目动态'
        const detail = getActivityDetail(log)
        const changes = getActivityChanges(log)
        const target = log.target && !action.includes(log.target) ? log.target : ''
        const time = log.createdAt || log.createTime

        return (
          <li key={log.id ?? index} className={cn('relative flex gap-3', !compact && 'pb-5 last:pb-0')}>
            {!compact && index < items.length - 1 && (
              <span className="absolute bottom-0 left-[16px] top-10 w-px bg-line-3" aria-hidden="true" />
            )}
            <ActivityAvatar log={log} compact={compact} />
            <div className="min-w-0 flex-1 pb-1">
              <p className={cn('leading-6 text-ink-2', compact ? 'text-xs' : 'text-sm')}>
                {log.operator && <span className="mr-1 font-semibold text-ink-1">{log.operator}</span>}
                <span>{action}</span>
                {target && <span className="ml-1 font-medium text-brand-600">{target}</span>}
              </p>
              {changes.length > 0 && (
                <div className="mt-1.5 flex flex-wrap gap-1.5">
                  {changes.slice(0, 4).map((change, changeIndex) => (
                    <span
                      key={`${change.field}-${changeIndex}`}
                      className="inline-flex items-center gap-1 rounded-md bg-surface-subtle px-2 py-1 text-xs leading-4 text-ink-3"
                    >
                      <span className="text-ink-4">{change.fieldName}</span>
                      <span className="line-through decoration-ink-5/60">{change.oldValue}</span>
                      <span className="text-ink-4">→</span>
                      <span className="font-medium text-ink-1">{change.newValue}</span>
                    </span>
                  ))}
                </div>
              )}
              {detail && (
                <p className="mt-1.5 rounded-md bg-surface-subtle px-2.5 py-1.5 text-xs leading-5 text-ink-3">
                  {detail}
                </p>
              )}
              {time && (
                <p className={cn('mt-1 text-ink-4', compact ? 'text-2xs' : 'text-xs')}>
                  {compact ? fromNow(time) : fmtDateTime(time)}
                </p>
              )}
            </div>
          </li>
        )
      })}
    </ol>
  )
}
