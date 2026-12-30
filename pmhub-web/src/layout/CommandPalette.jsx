import { useEffect, useState } from 'react'
import { Dialog, DialogPanel, Transition, TransitionChild } from '@headlessui/react'
import { useNavigate } from 'react-router-dom'
import { Search, FileText, FolderKanban, ListChecks, CornerDownLeft, ChevronRight } from 'lucide-react'
import { APPS } from './nav'
import { projectListApi } from '@/api/project'
import { taskListApi } from '@/api/task'
import { Empty } from '@/ui'
import { getRecents, pushRecent } from '@/lib/recents'

const PAGES = APPS.flatMap((a) =>
  [...a.modules, ...(a.subModules || [])].map((m) => ({
    key: `${a.key}/${m.key}`,
    label: `${a.label} · ${m.label}`,
    path: m.path,
    kind: 'page',
  }))
)
PAGES.push(
  { key: 'notify', label: '提醒中心', path: '/notify', kind: 'page' },
  { key: 'profile', label: '个人中心', path: '/profile', kind: 'page' }
)

const ICONS = { project: FolderKanban, task: ListChecks, page: FileText }

export default function CommandPalette({ open, onClose }) {
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const [projects, setProjects] = useState([])
  const [tasks, setTasks] = useState([])
  const [recents, setRecents] = useState([])
  const [active, setActive] = useState(0)

  useEffect(() => {
    if (!open) {
      setQ('')
      setProjects([])
      setTasks([])
      setActive(0)
    } else {
      setRecents(getRecents())
      setActive(0)
    }
  }, [open])

  useEffect(() => {
    if (!open || !q.trim()) return
    let dead = false
    const t = setTimeout(async () => {
      const [p, t2] = await Promise.all([
        projectListApi({ pageNum: 1, pageSize: 5, keyword: q }).catch(() => null),
        taskListApi({ pageNum: 1, pageSize: 5, keyword: q }).catch(() => null),
      ])
      if (dead) return
      setProjects(p?.list || [])
      setTasks(t2?.list || [])
    }, 220)
    return () => {
      dead = true
      clearTimeout(t)
    }
  }, [q, open])

  const searching = Boolean(q.trim())
  const recentItems = searching ? [] : recents
  const matchedPages = PAGES.filter((p) => !q || p.label.includes(q) || p.path.includes(q))
  // 无输入且已有最近记录时只展示最近查看，避免把整站导航一次性倒出来
  const pages = searching || recentItems.length === 0 ? matchedPages : []
  const visibleProjects = searching ? projects : []
  const visibleTasks = searching ? tasks : []

  const go = (item) => {
    if (item.title) pushRecent({ kind: item.kind || 'page', title: item.title, desc: item.desc, path: item.path })
    onClose()
    navigate(item.path)
  }

  const entries = [
    ...recentItems.map((r) => ({ ...r, go: () => go(r) })),
    ...pages.map((p) => ({ ...p, go: () => go({ ...p, title: p.label, desc: p.path }) })),
    ...visibleProjects.map((p) => ({
      kind: 'project',
      title: p.projectName,
      desc: [p.collegeName, p.runStageName].filter(Boolean).join(' · '),
      path: `/projects/${p.projectId}`,
      go: () => go({ kind: 'project', title: p.projectName, desc: p.collegeName || '项目详情', path: `/projects/${p.projectId}` }),
    })),
    ...visibleTasks.map((t) => ({
      kind: 'task',
      title: t.taskName,
      desc: t.projectName,
      path: `/tasks?taskId=${t.taskId}`,
      go: () => go({ kind: 'task', title: t.taskName, desc: t.projectName, path: `/tasks?taskId=${t.taskId}` }),
    })),
  ]

  const keyDown = (e) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setActive((v) => (v + 1) % Math.max(1, entries.length))
    }
    if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive((v) => (v - 1 + entries.length) % Math.max(1, entries.length))
    }
    if (e.key === 'Enter') {
      e.preventDefault()
      entries[active]?.go()
    }
  }

  const row = (item, idx) => (
    <Row
      key={item.key || item.path || item.title}
      item={item}
      active={active === idx}
      onClick={() => go(item)}
      onHover={() => setActive(idx)}
    />
  )

  const recentCount = recentItems.length
  const pageCount = pages.length
  const projectCount = visibleProjects.length

  return (
    <Transition show={open} as="div">
      <Dialog onClose={onClose} className="relative z-[1200]">
        <TransitionChild
          enter="duration-150 ease-out"
          enterFrom="opacity-0"
          enterTo="opacity-100"
          leave="duration-100 ease-in"
          leaveFrom="opacity-100"
          leaveTo="opacity-0"
        >
          <div className="fixed inset-0 bg-[#131d30]/35 backdrop-blur-[2px]" />
        </TransitionChild>

        <div className="fixed inset-x-0 top-[12vh] mx-auto w-[min(680px,92vw)]">
          <TransitionChild
            enter="duration-200 ease-out"
            enterFrom="opacity-0 -translate-y-2 scale-[0.97]"
            enterTo="opacity-100 translate-y-0 scale-100"
            leave="duration-150 ease-in"
            leaveFrom="opacity-100"
            leaveTo="opacity-0"
          >
            <DialogPanel className="overflow-hidden rounded-[16px] border border-line-2 bg-surface-elevated shadow-modal">
              <div className="p-3">
                <div className="flex h-11 items-center gap-2.5 rounded-[5px] border border-line-1 bg-surface-subtle px-3 transition-[border-color,box-shadow,background-color] duration-200 focus-within:border-brand-500 focus-within:bg-surface-card focus-within:shadow-[0_0_0_3px_rgba(31,111,255,0.10)]">
                  <Search size={17} strokeWidth={1.9} className="shrink-0 text-ink-3" />
                  <input
                    autoFocus
                    value={q}
                    onChange={(e) => {
                      setQ(e.target.value)
                      setActive(0)
                    }}
                    onKeyDown={keyDown}
                    placeholder="搜索项目、任务、页面…"
                    className="h-full flex-1 bg-transparent text-sm text-ink-1 outline-none placeholder:text-ink-4"
                  />
                  <kbd className="rounded-[4px] border border-line-2 bg-surface-card px-1.5 py-0.5 text-2xs font-medium text-ink-3">ESC</kbd>
                </div>
              </div>

              <div className="pm-scroll max-h-[56vh] overflow-y-auto border-t border-line-3 py-1.5">
                {entries.length === 0 && (
                  <div className="py-12">
                    <Empty text="没有找到相关内容" compact />
                  </div>
                )}

                {recentCount > 0 && (
                  <Group title="最近查看">
                    {recentItems.map((r, i) => row({ ...r, key: `recent-${r.path}` }, i))}
                  </Group>
                )}

                {pageCount > 0 && (
                  <Group title={searching ? '页面' : '页面导航'}>
                    {pages.map((p, i) =>
                      row({ ...p, title: p.label, desc: p.path, key: `page-${p.key}` }, recentCount + i)
                    )}
                  </Group>
                )}

                {projectCount > 0 && (
                  <Group title="项目">
                    {projects.map((p, i) =>
                      row(
                        {
                          key: `project-${p.projectId}`,
                          kind: 'project',
                          title: p.projectName,
                          desc: [p.collegeName, p.runStageName].filter(Boolean).join(' · '),
                          path: `/projects/${p.projectId}`,
                        },
                        recentCount + pageCount + i
                      )
                    )}
                  </Group>
                )}

                {visibleTasks.length > 0 && (
                  <Group title="任务">
                    {visibleTasks.map((t, i) =>
                      row(
                        {
                          key: `task-${t.taskId}`,
                          kind: 'task',
                          title: t.taskName,
                          desc: t.projectName,
                          path: `/tasks?taskId=${t.taskId}`,
                          projectName: t.projectName,
                        },
                        recentCount + pageCount + projectCount + i
                      )
                    )}
                  </Group>
                )}
              </div>

              <div className="flex items-center gap-4 border-t border-line-3 bg-surface-subtle px-4 py-2 text-xs text-ink-4">
                <span className="flex items-center gap-1">
                  <CornerDownLeft size={12} /> 打开
                </span>
                <span>↑ ↓ 选择</span>
                <span className="flex items-center gap-1">
                  <kbd className="rounded border border-line-2 bg-surface-card px-1 text-2xs">esc</kbd> 关闭
                </span>
                <span className="ml-auto hidden sm:inline">Ctrl/⌘ + K 唤起 · / 搜索列表</span>
              </div>
            </DialogPanel>
          </TransitionChild>
        </div>
      </Dialog>
    </Transition>
  )
}

function Group({ title, children }) {
  return (
    <div className="px-2 pb-1">
      <div className="px-2 pb-1 pt-2 text-xs font-medium text-ink-3">{title}</div>
      {children}
    </div>
  )
}

function Row({ item, active, onClick, onHover }) {
  const Icon = ICONS[item.kind] || FileText
  return (
    <button
      onMouseEnter={onHover}
      onClick={onClick}
      className={`group flex w-full items-center gap-3 rounded-[6px] px-2.5 py-2 text-left transition-colors duration-150 ${
        active ? 'bg-surface-active' : 'hover:bg-surface-hover'
      }`}
    >
      <span
        className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-[6px] ${
          active ? 'bg-surface-card text-brand-500 shadow-light' : 'bg-surface-subtle text-ink-3'
        }`}
      >
        <Icon size={15} strokeWidth={1.9} />
      </span>
      <span className="min-w-0 flex-1">
        <span className={`block truncate text-sm ${active ? 'font-medium text-ink-1' : 'text-ink-2'}`}>
          {item.title}
        </span>
        {item.desc && <span className="mt-0.5 block truncate text-xs text-ink-3">{item.desc}</span>}
      </span>
      {active && <ChevronRight size={14} className="shrink-0 text-brand-500" />}
    </button>
  )
}
