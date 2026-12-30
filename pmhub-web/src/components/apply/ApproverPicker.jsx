import { useEffect, useMemo, useRef, useState } from 'react'
import { Check, ChevronDown, X } from 'lucide-react'
import { cn } from '@/lib/cn'

/**
 * 审批人选择器：输入框内以标签展示已选人员，点击展开可搜索的多选下拉。
 *
 * @param value            已选用户 ID 列表
 * @param options          可选用户 [{ userId, userName, nickName, deptName }]
 * @param onChange         选择变化回调
 * @param fallbackById     用户不在可选列表时的兜底名称 { [userId]: 名称 }
 */
export default function ApproverPicker({ value = [], options = [], onChange, fallbackById = {} }) {
  const [open, setOpen] = useState(false)
  const [keyword, setKeyword] = useState('')
  const rootRef = useRef(null)

  useEffect(() => {
    if (!open) return undefined
    const handleOutside = (event) => {
      if (rootRef.current && !rootRef.current.contains(event.target)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutside)
    return () => document.removeEventListener('mousedown', handleOutside)
  }, [open])

  const optionMap = useMemo(() => {
    const map = new Map()
    options.forEach((item) => map.set(Number(item.userId), item))
    return map
  }, [options])

  const filtered = useMemo(() => {
    const kw = keyword.trim().toLowerCase()
    if (!kw) return options
    return options.filter((item) =>
      [item.nickName, item.userName, item.deptName].some((text) =>
        String(text || '').toLowerCase().includes(kw)
      )
    )
  }, [options, keyword])

  const selectedSet = useMemo(() => new Set(value.map(Number)), [value])

  const labelFor = (id) => {
    const item = optionMap.get(Number(id))
    if (item) return item.nickName || item.userName || `用户#${id}`
    if (fallbackById[id]) return fallbackById[id]
    return `用户#${id}`
  }

  const subLabelFor = (id) => {
    const item = optionMap.get(Number(id))
    if (item) return item.userName || item.deptName || ''
    return ''
  }

  const toggle = (id) => {
    const numericId = Number(id)
    const next = selectedSet.has(numericId)
      ? value.filter((v) => Number(v) !== numericId)
      : [...value, numericId].sort((a, b) => Number(a) - Number(b))
    onChange?.(next)
  }

  const remove = (id, event) => {
    event.stopPropagation()
    onChange?.(value.filter((v) => Number(v) !== Number(id)))
  }

  return (
    <div ref={rootRef} className="relative">
      <div
        role="button"
        tabIndex={0}
        aria-label="选择成员"
        aria-expanded={open}
        onClick={() => setOpen((prev) => !prev)}
        onKeyDown={(event) => {
          if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault()
            setOpen((prev) => !prev)
          }
        }}
        className={cn(
          'flex min-h-[34px] w-full cursor-pointer flex-wrap items-center gap-1.5 rounded-[5px] border bg-surface-card px-2 py-1 text-left transition-colors focus-ring',
          open ? 'border-brand-500 shadow-[0_0_0_2px_rgba(31,111,255,0.12)]' : 'border-line-1 hover:border-[#b5bfce]'
        )}
      >
        {value.length === 0 && (
          <span className="py-0.5 text-[13px] text-ink-5">请选择审批人</span>
        )}
        {value.map((id) => (
          <span
            key={id}
            className="inline-flex max-w-full items-center gap-1 rounded-[4px] bg-[#f1f3f6] px-2 py-0.5 text-xs text-ink-1"
            title={`${labelFor(id)}${subLabelFor(id) ? `（${subLabelFor(id)}）` : ''}`}
          >
            <span className="truncate">
              {labelFor(id)}
              {subLabelFor(id) ? `（${subLabelFor(id)}）` : ''}
            </span>
            <button
              type="button"
              aria-label={`移除${labelFor(id)}`}
              onClick={(event) => remove(id, event)}
              className="rounded-full p-0.5 text-ink-3 transition-colors hover:bg-black/10 hover:text-ink-1"
            >
              <X size={11} strokeWidth={2.2} />
            </button>
          </span>
        ))}
        <ChevronDown
          size={14}
          strokeWidth={1.9}
          className={cn(
            'ml-auto shrink-0 text-ink-3 transition-transform duration-150',
            open && 'rotate-180'
          )}
        />
      </div>

      {open && (
        <div className="absolute left-0 top-full z-50 mt-1 w-full overflow-hidden rounded-[8px] border border-line-2 bg-surface-card shadow-pop">
          <div className="border-b border-line-2 p-2">
            <input
              autoFocus
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
              placeholder="搜索姓名、账号或部门"
              className="h-7 w-full rounded-[4px] border border-line-1 px-2 text-xs text-ink-1 outline-none placeholder:text-ink-5 focus:border-brand-500"
            />
          </div>
          <div className="max-h-[220px] overflow-y-auto p-1.5">
            {filtered.length === 0 && (
              <div className="px-2 py-5 text-center text-xs text-ink-3">没有匹配的人员</div>
            )}
            {filtered.map((item) => {
              const checked = selectedSet.has(Number(item.userId))
              return (
                <button
                  key={item.userId}
                  type="button"
                  onClick={() => toggle(item.userId)}
                  className={cn(
                    'flex w-full items-center gap-2 rounded-[6px] px-2 py-1.5 text-left text-[13px] transition-colors',
                    checked ? 'bg-brand-50 text-brand-600' : 'text-ink-1 hover:bg-surface-hover'
                  )}
                >
                  <span
                    className={cn(
                      'flex h-4 w-4 shrink-0 items-center justify-center rounded-[4px] border',
                      checked ? 'border-brand-500 bg-brand-500 text-white' : 'border-line-1 bg-surface-card'
                    )}
                  >
                    {checked && <Check size={11} strokeWidth={2.8} />}
                  </span>
                  <span className="min-w-0 flex-1 truncate">
                    {item.nickName}
                    {item.userName ? <span className="ml-1 text-xs text-ink-3">（{item.userName}）</span> : null}
                  </span>
                  {item.deptName && (
                    <span className="shrink-0 text-xs text-ink-4">{item.deptName}</span>
                  )}
                </button>
              )
            })}
          </div>
        </div>
      )}
    </div>
  )
}