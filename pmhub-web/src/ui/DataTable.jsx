import { Fragment, useEffect, useState } from 'react'
import { ArrowUpDown, ArrowUp, ArrowDown } from 'lucide-react'
import { cn } from '@/lib/cn'
import { Checkbox } from './Control'
import Empty from './Empty'
import { Skeleton } from './Empty'
import { useUiStore } from '@/store/ui'

/**
 * 加载骨架延迟显示：接口很快返回时（本地环境通常 <200ms）不显示骨架，
 * 避免每次切页面都「骨架屏闪一下再出数据」。超过 260ms 才认为真的在等数据。
 */
const SKELETON_DELAY = 260

/**
 * 自研数据表格。
 * columns: [{ key, title, width, align, render(row, index), sortable, className, headerClassName, sticky }]
 * sticky: 'right' 时该列固定在表格右侧，窄屏横向滚动时仍可见（常用于“操作”列）。
 * 支持行选择、行点击、紧凑模式、粘性表头、外部滚动。
 */
export default function DataTable({
  columns = [],
  data = [],
  loading = false,
  rowKey = 'id',
  onRowClick,
  selectable = false,
  selectedKeys = [],
  onSelectionChange,
  emptyText = '暂无数据',
  empty,
  footer,
  className,
  bodyClassName,
  dense,
  minWidth,
  sort,
  onSortChange,
  rowClassName,
  fixed,
}) {
  const globalDensity = useUiStore((s) => s.tableDensity)
  const compact = dense ?? globalDensity === 'compact'

  // 骨架屏延迟出现：loading 先置位，但只有持续超过 SKELETON_DELAY 才真正显示骨架。
  // 已有数据时刷新（如切筛选、重新搜索）保留旧行，等新数据替换，避免整表闪成骨架
  const [showSkeleton, setShowSkeleton] = useState(false)
  useEffect(() => {
    if (!loading) {
      setShowSkeleton(false)
      return undefined
    }
    const timer = setTimeout(() => setShowSkeleton(true), SKELETON_DELAY)
    return () => clearTimeout(timer)
  }, [loading])

  const skeletonVisible = showSkeleton && data.length === 0
  const rowsVisible = !loading || data.length > 0

  const getKey = (row, i) => (typeof rowKey === 'function' ? rowKey(row) : row[rowKey] ?? i)
  const allChecked = data.length > 0 && data.every((r, i) => selectedKeys.includes(getKey(r, i)))
  const someChecked = data.some((r, i) => selectedKeys.includes(getKey(r, i)))

  const toggleAll = () => {
    if (allChecked) onSelectionChange?.([])
    else onSelectionChange?.(data.map((r, i) => getKey(r, i)))
  }
  const toggleOne = (key) => {
    onSelectionChange?.(
      selectedKeys.includes(key) ? selectedKeys.filter((k) => k !== key) : [...selectedKeys, key]
    )
  }

  const headerCell = (col) => {
    const active = sort?.key === col.key
    return (
      <th
        key={col.key}
        // 表头对齐用内联样式：全局 .pm-table thead th 带了 text-left，
        // 单靠 text-right 工具类会被这条选择器的优先级盖掉，导致数字列的表头左对齐、数字右对齐
        style={{
          width: col.width,
          textAlign: col.align === 'center' ? 'center' : col.align === 'right' ? 'right' : undefined,
        }}
        className={cn('whitespace-nowrap', col.sticky === 'right' && 'pm-cell-sticky-head', col.headerClassName)}
      >
        {col.sortable ? (
          <button
            className="inline-flex items-center gap-1 hover:text-brand-500"
            onClick={() =>
              onSortChange?.({
                key: col.key,
                order: active && sort.order === 'asc' ? 'desc' : 'asc',
              })
            }
          >
            {col.title}
            {active ? (
              sort.order === 'asc' ? (
                <ArrowUp size={12} className="text-brand-500" />
              ) : (
                <ArrowDown size={12} className="text-brand-500" />
              )
            ) : (
              <ArrowUpDown size={12} className="text-ink-5" />
            )}
          </button>
        ) : (
          col.title
        )}
      </th>
    )
  }

  return (
    <div className={cn('relative flex min-h-0 flex-col', className)}>
      <div className={cn('min-h-0 flex-1 overflow-auto', bodyClassName)}>
        <table
          className={cn('pm-table', fixed && 'table-fixed')}
          data-density={compact ? 'compact' : 'comfortable'}
          style={{ minWidth: minWidth || '100%' }}
        >
          <thead>
            <tr>
              {selectable && (
                <th style={{ width: 40 }} className="pr-0">
                  <Checkbox
                    checked={allChecked}
                    indeterminate={!allChecked && someChecked}
                    onChange={toggleAll}
                  />
                </th>
              )}
              {columns.map(headerCell)}
            </tr>
          </thead>
          <tbody>
            {skeletonVisible &&
              Array.from({ length: 6 }).map((_, i) => (
                <tr key={`sk${i}`}>
                  {selectable && <td />}
                  {columns.map((c, j) => (
                    <td key={c.key}>
                      <Skeleton className="h-4" style={{ width: `${40 + ((i + j) % 4) * 15}%` }} />
                    </td>
                  ))}
                </tr>
              ))}

            {rowsVisible &&
              data.map((row, i) => {
                const key = getKey(row, i)
                const selected = selectedKeys.includes(key)
                return (
                  <tr
                    key={key}
                    data-row-key={key}
                    className={cn(
                      selected && 'is-selected',
                      onRowClick && 'cursor-pointer',
                      rowClassName?.(row)
                    )}
                    onClick={() => onRowClick?.(row, i)}
                  >
                    {selectable && (
                      <td onClick={(e) => e.stopPropagation()}>
                        <Checkbox checked={selected} onChange={() => toggleOne(key)} />
                      </td>
                    )}
                    {columns.map((c) => (
                      <td
                        key={c.key}
                        className={cn(
                          c.align === 'center' && 'text-center',
                          c.align === 'right' && 'text-right',
                          c.ellipsis && 'truncate',
                          c.sticky === 'right' && 'pm-cell-sticky-body',
                          c.className
                        )}
                        style={c.width ? { width: c.width } : undefined}
                      >
                        {c.render ? c.render(row, i) : row[c.key] ?? <span className="text-ink-5">—</span>}
                      </td>
                    ))}
                  </tr>
                )
              })}
          </tbody>
        </table>

        {!loading && !skeletonVisible && data.length === 0 && (empty || <Empty text={emptyText} />)}
      </div>
      {footer && <div className="border-t border-line-3">{footer}</div>}
    </div>
  )
}
