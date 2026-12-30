import { createContext, useContext, useEffect, useRef, useState } from 'react'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import Sidebar from './Sidebar'
import Topbar from './Topbar'
import CommandPalette from './CommandPalette'
import { resolveRoute } from './nav'
import { useAuthStore } from '@/store/auth'
import { applyTodoCountApi, notifyStatsApi } from '@/api/task'
import { Toaster } from '@/ui'

const ShellContext = createContext(null)
export const useShell = () => useContext(ShellContext)

export default function AppShell() {
  const location = useLocation()
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)
  const [searchOpen, setSearchOpen] = useState(false)
  const [counts, setCounts] = useState({ todo: 0, notify: 0 })
  const mainRef = useRef(null)
  const scrollRaf = useRef(0)

  const { app, module } = resolveRoute(location.pathname, location.search)
  const scrollKey = `${location.pathname}${location.search}`

  // 列表进入详情再返回时恢复原滚动位置；新页面没有历史位置则回到顶部。
  // 列表数据异步渲染，需等待内容高度撑开后再恢复，最多尝试 1s。
  useEffect(() => {
    const el = mainRef.current
    if (!el) return undefined
    const saved = Number(window.sessionStorage.getItem(`pmhub:scroll:${scrollKey}`) || 0)
    if (!saved) {
      el.scrollTo({ top: 0 })
      return undefined
    }
    let tries = 0
    const timer = window.setInterval(() => {
      tries += 1
      if (el.scrollHeight >= saved + el.clientHeight - 2 || tries > 20) {
        el.scrollTop = saved
        window.clearInterval(timer)
      }
    }, 50)
    return () => window.clearInterval(timer)
  }, [scrollKey])

  const saveScrollPosition = () => {
    const el = mainRef.current
    if (!el) return
    window.cancelAnimationFrame(scrollRaf.current)
    scrollRaf.current = window.requestAnimationFrame(() => {
      window.sessionStorage.setItem(`pmhub:scroll:${scrollKey}`, String(el.scrollTop))
    })
  }

  useEffect(() => {
    Promise.all([applyTodoCountApi().catch(() => 0), notifyStatsApi({}).catch(() => null)]).then(
      ([todo, stats]) => setCounts({ todo: Number(todo) || 0, notify: Number(stats?.unread) || 0 })
    )
  }, [location.pathname])

  // Ctrl/Cmd + K 唤起全局搜索；"/" 聚焦当前列表页搜索框
  useEffect(() => {
    const onKey = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setSearchOpen(true)
        return
      }
      if (e.key === 'Escape') setSearchOpen(false)

      const target = e.target
      const typing =
        target instanceof HTMLInputElement ||
        target instanceof HTMLTextAreaElement ||
        target instanceof HTMLSelectElement ||
        target?.isContentEditable
      if (e.key === '/' && !typing && !e.ctrlKey && !e.metaKey && !e.altKey) {
        if (document.querySelector('[role="dialog"]')) return
        const search = mainRef.current?.querySelector('input[placeholder*="搜索"]')
        if (search && !search.disabled) {
          e.preventDefault()
          search.focus()
          search.select?.()
        }
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  const refreshCounts = () => {
    Promise.all([applyTodoCountApi().catch(() => 0), notifyStatsApi({}).catch(() => null)]).then(
      ([todo, stats]) => setCounts({ todo: Number(todo) || 0, notify: Number(stats?.unread) || 0 })
    )
  }

  return (
    <ShellContext.Provider value={{ refreshCounts, ...counts }}>
      <div className="flex h-full overflow-hidden bg-surface-page">
        <a
          href="#pm-main"
          className="sr-only z-[1300] rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white focus:not-sr-only focus:absolute focus:left-4 focus:top-4"
        >
          跳到主内容
        </a>
        <Sidebar
          currentApp={app}
          currentModule={module}
          notifyCount={counts.notify}
          todoCount={counts.todo}
        />

        <div className="flex min-w-0 flex-1 flex-col">
          <Topbar
            appKey={app}
            moduleKey={module}
            notifyCount={counts.notify}
          />

          {/* 滚动容器固定预留滚动条宽度，切换页面时内容不会因滚动条出现/消失而左右跳动 */}
          <main
            id="pm-main"
            ref={mainRef}
            tabIndex={-1}
            data-module={location.pathname.startsWith('/monitor') ? 'monitor' : 'default'}
            onScroll={saveScrollPosition}
            className="pm-scroll pm-main min-h-0 flex-1 overflow-y-auto bg-surface-page outline-none"
          >
            <Outlet context={{ user, refreshCounts }} />
          </main>
        </div>

        <CommandPalette open={searchOpen} onClose={() => setSearchOpen(false)} />
        <Toaster />
      </div>
    </ShellContext.Provider>
  )
}
