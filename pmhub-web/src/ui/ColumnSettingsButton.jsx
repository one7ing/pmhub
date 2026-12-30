import { useEffect, useRef, useState } from 'react'
import { Check, RotateCcw, Settings2 } from 'lucide-react'
import { cn } from '@/lib/cn'

/**
 * 表格右上角“列设置”弹层。与 useColumnPreferences 配合使用。
 */
export default function ColumnSettingsButton({
  columns = [],
  hiddenKeys = [],
  onToggle,
  onReset,
  isHideable = () => true,
  className,
}) {
  const [open, setOpen] = useState(false)
  const rootRef = useRef(null)

  useEffect(() => {
    if (!open) return undefined
    const onPointerDown = (e) => {
      if (rootRef.current && !rootRef.current.contains(e.target)) setOpen(false)
    }
    const onKey = (e) => e.key === 'Escape' && setOpen(false)
    document.addEventListener('mousedown', onPointerDown)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onPointerDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  const hideableColumns = columns.filter(isHideable)
  const visibleCount = hideableColumns.filter((c) => !hiddenKeys.includes(c.key)).length

  return (
    <div ref={rootRef} className={cn('relative', className)}>
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        title="列显示设置"
        aria-label="列显示设置"
        aria-expanded={open}
        className={cn(
          'inline-flex h-9 w-9 items-center justify-center rounded-lg border border-line-2 bg-surface-card text-ink-3 transition-colors',
          open ? 'border-brand-400 text-brand-600' : 'hover:border-brand-300 hover:text-brand-600'
        )}
      >
        <Settings2 size={15} />
      </button>

      {open && (
        <div className="absolute right-0 z-[300] mt-2 w-60 overflow-hidden rounded-xl border border-line-2 bg-surface-elevated shadow-pop">
          <div className="flex items-center justify-between border-b border-line-3 px-3.5 py-2.5">
            <span className="text-[13px] font-semibold text-ink-1">显示列</span>
            <button
              type="button"
              onClick={onReset}
              className="inline-flex items-center gap-1 text-xs font-medium text-brand-600 hover:text-brand-700"
            >
              <RotateCcw size={12} /> 重置
            </button>
          </div>
          <div className="pm-scroll max-h-72 overflow-y-auto p-1.5">
            {hideableColumns.map((col) => {
              const checked = !hiddenKeys.includes(col.key)
              const lastVisible = checked && visibleCount <= 1
              return (
                <button
                  key={col.key}
                  type="button"
                  disabled={lastVisible}
                  onClick={() => onToggle(col.key)}
                  className={cn(
                    'flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-left text-[13px] transition-colors',
                    lastVisible ? 'cursor-not-allowed text-ink-4' : 'text-ink-2 hover:bg-surface-hover'
                  )}
                >
                  <span
                    className={cn(
                      'flex h-4 w-4 shrink-0 items-center justify-center rounded border transition-colors',
                      checked ? 'border-brand-500 bg-brand-500 text-white' : 'border-line-1 bg-surface-card'
                    )}
                  >
                    {checked && <Check size={11} strokeWidth={3} />}
                  </span>
                  <span className="min-w-0 flex-1 truncate">{col.title}</span>
                </button>
              )
            })}
          </div>
          <div className="border-t border-line-3 bg-surface-subtle px-3.5 py-2 text-xs text-ink-4">
            偏好仅保存在当前浏览器
          </div>
        </div>
      )}
    </div>
  )
}
