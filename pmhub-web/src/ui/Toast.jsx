import { useEffect, useState } from 'react'
import { create } from 'zustand'
import { CheckCircle2, AlertTriangle, XCircle, Info, X } from 'lucide-react'
import { cn } from '@/lib/cn'

let seq = 0
const useToast = create((set) => ({
  items: [],
  push: (item) => {
    const id = ++seq
    const now = Date.now()
    set((s) => {
      // 相同文案 1.5s 内只保留一条，避免并发请求失败时刷屏遮挡页面
      const dup = s.items.some((i) => i.type === item.type && i.message === item.message && now - (i.at || 0) < 1500)
      if (dup) return s
      return { items: [...s.items.slice(-3), { ...item, id, at: now }] }
    })
    setTimeout(() => {
      set((s) => ({ items: s.items.filter((i) => i.id !== id) }))
    }, item.duration ?? 2600)
  },
  remove: (id) => set((s) => ({ items: s.items.filter((i) => i.id !== id) })),
}))

const api = {
  success: (message, duration) => useToast.getState().push({ type: 'success', message, duration }),
  error: (message, duration) => useToast.getState().push({ type: 'error', message, duration }),
  warning: (message, duration) => useToast.getState().push({ type: 'warning', message, duration }),
  info: (message, duration) => useToast.getState().push({ type: 'info', message, duration }),
}

export const toast = api

const ICONS = {
  success: <CheckCircle2 size={16} strokeWidth={1.9} className="text-success" />,
  error: <XCircle size={16} strokeWidth={1.9} className="text-danger" />,
  warning: <AlertTriangle size={16} strokeWidth={1.9} className="text-warning" />,
  info: <Info size={16} strokeWidth={1.9} className="text-brand-500" />,
}

export function Toaster() {
  const items = useToast((s) => s.items)
  const remove = useToast((s) => s.remove)
  const [mounted, setMounted] = useState(false)
  useEffect(() => setMounted(true), [])
  if (!mounted) return null

  return (
    <div className="pointer-events-none fixed left-1/2 top-[72px] z-[9999] flex -translate-x-1/2 flex-col items-center gap-2">
      {items.map((t) => (
        <div
          key={t.id}
          className={cn(
            'pointer-events-auto flex min-w-[240px] max-w-[420px] animate-toastIn items-center gap-2 rounded-[8px] border bg-surface-card px-3.5 py-2.5 text-sm text-ink-1 shadow-pop',
            t.type === 'error' ? 'border-danger-border' : 'border-line-3'
          )}
        >
          {ICONS[t.type] || ICONS.info}
          <span className="flex-1 leading-5">{t.message}</span>
          <button
            className="rounded-[4px] p-0.5 text-ink-4 transition-colors duration-150 hover:bg-surface-hover hover:text-ink-1"
            onClick={() => remove(t.id)}
            aria-label="关闭"
          >
            <X size={14} />
          </button>
        </div>
      ))}
    </div>
  )
}