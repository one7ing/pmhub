import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { cn } from '@/lib/cn'
import { APPS } from './nav'
import { useUiStore } from '@/store/ui'
import { useAuthStore } from '@/store/auth'
import ElIcon from '@/ui/ElIcon'

/** PmHub 标识：hex 网络图形 + 字标，图形不改 */
export function Logo({ collapsed }) {
  return (
    <div className="flex items-center gap-2 overflow-hidden">
      <img src="/logo.png" alt="pmhub" className="h-7 w-7 shrink-0 select-none object-contain" />
      {!collapsed && <span className="pm-side-brand-title select-none">pmhub</span>}
    </div>
  )
}

export default function Sidebar({ currentApp, currentModule, notifyCount, todoCount }) {
  const navigate = useNavigate()
  const collapsed = useUiStore((s) => s.sidebarCollapsed)
  const roleList = useAuthStore((s) => s.roles)
  const permissionList = useAuthStore((s) => s.permissions)
  const isAdmin = roleList.includes('admin') || permissionList.includes('*:*:*')
  const [expandedApps, setExpandedApps] = useState({})

  // 按登录返回的权限点过滤菜单：管理端页面仅超管可见，子项全部无权时隐藏父分组
  const canAccess = (m) => {
    if (m.adminOnly) return isAdmin
    if (!m.perm) return true
    return isAdmin || permissionList.includes(m.perm)
  }
  const visibleApps = APPS.map((app) => {
    const children = [...(app.modules || []), ...(app.subModules || [])].filter(canAccess)
    return { ...app, children }
  }).filter((app) => app.children.length > 0)

  // 手风琴：只展开当前所在的父菜单，避免多个分组同时展开把菜单撑长、挤出滚动条
  useEffect(() => {
    if (currentApp) setExpandedApps({ [currentApp]: true })
  }, [currentApp])

  const toggleApp = (key) =>
    setExpandedApps((prev) => (prev[key] ? {} : { [key]: true }))

  return (
    <aside className={cn('pm-side', collapsed && 'is-collapsed')}>
      {/* 品牌：保留真实 pmhub Logo 与字标 */}
      <div className="pm-side-brand">
        <button
          onClick={() => navigate('/')}
          className="rounded-[5px] focus-ring"
          title="返回工作台"
        >
          <Logo collapsed={collapsed} />
        </button>
      </div>

      {/* 菜单：真实 PMHub 功能导航，视觉对齐原型侧边栏 */}
      <nav className={cn('pm-side-nav sidebar-scroll', collapsed && 'items-center')}>
        {visibleApps.map((app) => {
          const children = app.children
          const hasChildren = children.length > 1
          const expanded = !!expandedApps[app.key]
          const childActive = children.some((m) => m.key === currentModule)
          const onSub = currentApp === app.key && childActive
          const topActive = currentApp === app.key && !onSub
          return (
            <div key={app.key} className={collapsed ? 'flex flex-col items-center' : undefined} style={collapsed ? undefined : { width: '100%' }}>
              <button
                type="button"
                onClick={() => {
                  if (hasChildren) {
                    if (collapsed) {
                      navigate(children[0].path)
                    } else {
                      toggleApp(app.key)
                    }
                  } else {
                    navigate(children[0].path)
                  }
                }}
                className={cn(
                  'pm-side-item relative',
                  topActive && 'active-top',
                  onSub && 'active-parent',
                  hasChildren && expanded && !topActive && 'is-open'
                )}
                title={collapsed ? app.label : undefined}
              >
                <span className="pm-side-icon">
                  <ElIcon name={app.icon} size={17} />
                </span>
                <span className="pm-side-label">{app.label}</span>
                {app.key === 'apply' && todoCount > 0 ? (
                  <span className="pm-side-badge">{todoCount > 99 ? '99+' : todoCount}</span>
                ) : null}
                {app.key === 'notify' && notifyCount > 0 ? <span className="pm-side-dot" /> : null}
                {hasChildren ? <ElIcon name="ArrowDown" size={13} className="pm-side-chev" /> : null}
              </button>

              {!collapsed && hasChildren && expanded && (
                <div className="pm-side-sub">
                  {children.map((m, idx) => {
                    const showGroupTitle = m.group && (idx === 0 || children[idx - 1].group !== m.group)
                    return (
                      <div key={m.key} className={!m.group ? undefined : 'w-full'}>
                        {showGroupTitle && <div className="pm-side-group-title">{m.group}</div>}
                        <button
                          type="button"
                          onClick={() => navigate(m.path)}
                          className={cn(
                            'pm-side-subitem',
                            currentApp === app.key && currentModule === m.key && 'active'
                          )}
                        >
                          <span className="truncate">{m.label}</span>
                        </button>
                      </div>
                    )
                  })}
                </div>
              )}
            </div>
          )
        })}
      </nav>
    </aside>
  )
}