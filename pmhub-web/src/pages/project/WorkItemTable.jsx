import { Pencil, Trash2 } from 'lucide-react'
import { Checkbox, Dropdown, Empty, IconButton, Progress } from '@/ui'
import { fmtDate } from '@/lib/format'
import { cn } from '@/lib/cn'
import { PriorityBadge, StatusBadge, UserCell, WorkItemTypeBadge, WorkItemTypeIcon } from './workItemUi'

/** 工作项列表列定义：前两列固定，其余可在「列设置」中显隐 */
export const WORK_ITEM_COLUMNS = [
  { key: 'identifier', label: '编号', width: 76, lock: true },
  { key: 'taskName', label: '工作项', minWidth: 168, lock: true },
  { key: 'projectName', label: '所属项目', width: 96, projectOnly: true },
  { key: 'workItemType', label: '类型', width: 54 },
  { key: 'status', label: '状态', width: 78 },
  { key: 'taskPriority', label: '优先级', width: 66 },
  { key: 'executor', label: '负责人', width: 76 },
  { key: 'createdByName', label: '创建人', width: 72 },
  { key: 'stageName', label: '所属阶段', width: 88 },
  { key: 'taskProcess', label: '进度', width: 82 },
  { key: 'createdTime', label: '创建时间', width: 88 },
  { key: 'updatedTime', label: '更新时间', width: 88 },
]

/** 列设置：以菜单勾选项控制表格列的显示隐藏 */
export function WorkItemColumnSettings({ hiddenCols = [], onChange, showProject }) {
  const columns = WORK_ITEM_COLUMNS.filter((c) => !c.lock && (!c.projectOnly || showProject))
  const toggle = (key) => {
    onChange(hiddenCols.includes(key) ? hiddenCols.filter((k) => k !== key) : [...hiddenCols, key])
  }
  return (
    <Dropdown
      align="right"
      button={
        <button
          type="button"
          className="inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-1 bg-surface-card px-2.5 text-xs text-ink-2 transition-colors hover:border-brand-400 hover:text-brand-600"
          title="列设置"
        >
          列设置
        </button>
      }
      items={columns.map((c) => ({
        key: c.key,
        label: c.label,
        checked: !hiddenCols.includes(c.key),
        onClick: () => toggle(c.key),
      }))}
    />
  )
}

function Cell({ column, row, showProject }) {
  switch (column.key) {
    case 'identifier':
      return (
        <span className="font-mono text-xs text-ink-3" title={row.identifier}>
          {row.identifier || '—'}
        </span>
      )
    case 'taskName':
      return (
        <span className="flex min-w-0 items-center gap-2" title={row.taskName}>
          <WorkItemTypeIcon type={row.workItemType} size={20} />
          <span className="truncate text-[13px] font-medium text-ink-1 transition-colors group-hover:text-brand-600">
            {row.taskName}
          </span>
        </span>
      )
    case 'projectName':
      return showProject ? (
        <span className="block truncate text-xs text-ink-2" title={row.projectName}>
          {row.projectName || '—'}
        </span>
      ) : null
    case 'workItemType':
      return <WorkItemTypeBadge type={row.workItemType} showIcon={false} />
    case 'status':
      return <StatusBadge status={row.status} />
    case 'taskPriority':
      return <PriorityBadge value={row.taskPriority} />
    case 'executor':
      return <UserCell name={row.executor} />
    case 'createdByName':
      return <UserCell name={row.createdByName || row.createdBy} emptyText="—" />
    case 'stageName':
      return <span className="block truncate text-xs text-ink-2" title={row.stageName}>{row.stageName || '—'}</span>
    case 'taskProcess':
      return (
        <Progress
          value={row.status === 2 ? 100 : row.taskProcess}
          size="sm"
          tone={row.status === 2 ? 'success' : 'primary'}
          showLabel
          className="max-w-[76px]"
        />
      )
    case 'createdTime':
      return <span className="text-xs tabular-nums text-ink-3">{fmtDate(row.createdTime)}</span>
    case 'updatedTime':
      return <span className="text-xs tabular-nums text-ink-3">{fmtDate(row.updatedTime)}</span>
    default:
      return null
  }
}

/**
 * 工作项表格（ONES 列表风格：无竖线、浅分隔、整行悬浮）。
 * 供项目详情「工作项」页签与「工作项」全局列表复用。
 */
export default function WorkItemTable({
  rows = [],
  loading = false,
  hiddenCols = [],
  showProject = false,
  selectedIds,
  onToggleSelect,
  onToggleAll,
  onRowClick,
  onEdit,
  onDelete,
  emptyText = '还没有工作项',
  emptyAction,
}) {
  const columns = WORK_ITEM_COLUMNS.filter(
    (c) => (!c.projectOnly || showProject) && !hiddenCols.includes(c.key)
  )
  const selectable = !!onToggleSelect
  const allChecked = selectable && rows.length > 0 && rows.every((r) => selectedIds?.has(r.taskId))
  const someChecked = selectable && rows.some((r) => selectedIds?.has(r.taskId))

  if (!rows.length) {
    return (
      <div className="py-6">
        {loading ? (
          <div className="space-y-2 px-4">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="h-10 animate-pulse rounded bg-surface-subtle" />
            ))}
          </div>
        ) : (
          <Empty text={emptyText} description="可以调整筛选条件，或直接新建一个工作项" action={emptyAction} />
        )}
      </div>
    )
  }

  return (
    <div className="relative overflow-x-auto">
      <table className="pm-table pm-table-dense w-full table-fixed" style={{ minWidth: 1016 }}>
        <colgroup>
          {selectable && <col style={{ width: 36 }} />}
          {columns.map((c) => (
            <col key={c.key} style={c.width ? { width: c.width } : undefined} />
          ))}
          {(onEdit || onDelete) && <col style={{ width: 54 }} />}
        </colgroup>
        <thead>
          <tr>
            {selectable && (
              <th style={{ width: 36, paddingLeft: 12, paddingRight: 4 }}>
                <Checkbox
                  checked={allChecked}
                  indeterminate={!allChecked && someChecked}
                  onChange={() => onToggleAll?.(!allChecked)}
                />
              </th>
            )}
            {columns.map((c) => (
              <th key={c.key}>{c.label}</th>
            ))}
            {(onEdit || onDelete) && (
              <th style={{ width: 54, paddingLeft: 4, paddingRight: 8, textAlign: 'right' }}>操作</th>
            )}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => {
            const checked = !!selectedIds?.has(row.taskId)
            return (
              <tr
                key={row.taskId}
                onClick={() => onRowClick?.(row)}
                className={cn('group cursor-pointer', checked && 'is-selected')}
              >
                {selectable && (
                  <td style={{ paddingLeft: 12, paddingRight: 4 }} onClick={(e) => e.stopPropagation()}>
                    <Checkbox checked={checked} onChange={() => onToggleSelect?.(row.taskId, !checked)} />
                  </td>
                )}
                {columns.map((c) => (
                  <td key={c.key} className="align-middle">
                    <Cell column={c} row={row} showProject={showProject} />
                  </td>
                ))}
                {(onEdit || onDelete) && (
                  <td style={{ paddingLeft: 4, paddingRight: 8 }} className="text-right" onClick={(e) => e.stopPropagation()}>
                    <div className="flex items-center justify-end gap-0.5 opacity-0 transition-opacity group-hover:opacity-100">
                      {onEdit && (
                        <IconButton icon={Pencil} size={24} tip="编辑" onClick={() => onEdit(row)} />
                      )}
                      {onDelete && (
                        <IconButton
                          icon={Trash2}
                          size={24}
                          tip="删除"
                          className="hover:bg-danger-bg hover:text-danger-fg"
                          onClick={() => onDelete(row)}
                        />
                      )}
                    </div>
                  </td>
                )}
              </tr>
            )
          })}
        </tbody>
      </table>
      {loading && (
        <div className="pointer-events-none absolute inset-0 flex items-start justify-center bg-surface-card/40 pt-20 text-xs text-ink-3">
          加载中…
        </div>
      )}
    </div>
  )
}

