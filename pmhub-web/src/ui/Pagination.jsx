import { ChevronLeft, ChevronRight, MoreHorizontal } from 'lucide-react'
import { cn } from '@/lib/cn'
import Select from './Select'

/** 分页：总数 + 页码 + 每页条数，ONES 的紧凑样式 */
export default function Pagination({
  total = 0,
  page = 1,
  pageSize = 10,
  onChange,
  onPageSizeChange,
  pageSizes = [10, 20, 50],
  className,
}) {
  const pages = Math.max(1, Math.ceil(total / pageSize))
  const go = (p) => {
    if (p < 1 || p > pages || p === page) return
    onChange?.(p)
  }

  const items = []
  const push = (v) => items.push(v)
  if (pages <= 7) {
    for (let i = 1; i <= pages; i++) push(i)
  } else {
    push(1)
    if (page > 3) push('…l')
    for (let i = Math.max(2, page - 1); i <= Math.min(pages - 1, page + 1); i++) push(i)
    if (page < pages - 2) push('…r')
    push(pages)
  }

  return (
    <div className={cn('flex flex-wrap items-center justify-between gap-3 py-3', className)}>
      <div className="flex items-center gap-3 text-[13px] text-ink-3">
        <span>
          共 <span className="tabular-nums font-medium text-ink-1">{total}</span> 条
        </span>
        {onPageSizeChange && (
          <span className="flex items-center gap-1.5">
            <Select
              size="sm"
              clearable={false}
              className="w-[104px]"
              value={pageSize}
              onChange={(v) => onPageSizeChange(Number(v))}
              options={pageSizes.map((s) => ({ label: `${s} 条/页`, value: s }))}
            />
          </span>
        )}
      </div>

      <div className="flex items-center gap-1.5">
        <button
          className="flex h-8 w-8 items-center justify-center rounded-[4px] border border-line-2 bg-surface-card text-ink-2 transition-colors duration-150 hover:border-brand-300 hover:bg-brand-50 hover:text-brand-500 disabled:cursor-not-allowed disabled:text-ink-5 disabled:hover:border-line-2 disabled:hover:bg-transparent disabled:hover:text-ink-5"
          disabled={page <= 1}
          onClick={() => go(page - 1)}
          aria-label="上一页"
        >
          <ChevronLeft size={15} strokeWidth={1.9} />
        </button>

        {items.map((it) =>
          typeof it === 'number' ? (
            <button
              key={it}
              onClick={() => go(it)}
              className={cn(
                'h-7 min-w-7 rounded-[4px] px-2 text-[13px] font-medium tabular-nums transition-colors duration-150',
                it === page
                  ? 'bg-brand-500 font-medium text-white'
                  : 'text-ink-2 hover:bg-surface-hover'
              )}
            >
              {it}
            </button>
          ) : (
            <span key={it} className="flex h-8 w-8 items-center justify-center text-ink-4">
              <MoreHorizontal size={15} />
            </span>
          )
        )}

        <button
          className="flex h-8 w-8 items-center justify-center rounded-[4px] border border-line-2 bg-surface-card text-ink-2 transition-colors duration-150 hover:border-brand-300 hover:bg-brand-50 hover:text-brand-500 disabled:cursor-not-allowed disabled:text-ink-5 disabled:hover:border-line-2 disabled:hover:bg-transparent disabled:hover:text-ink-5"
          disabled={page >= pages}
          onClick={() => go(page + 1)}
          aria-label="下一页"
        >
          <ChevronRight size={15} strokeWidth={1.9} />
        </button>
      </div>
    </div>
  )
}
