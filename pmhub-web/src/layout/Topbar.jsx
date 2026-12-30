import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { Rows2, Rows3 } from 'lucide-react'
import { cn } from '@/lib/cn'
import { getApp } from './nav'
import Avatar from '@/ui/Avatar'
import ProjectIcon from '@/ui/ProjectIcon'
import Dropdown from '@/ui/Dropdown'
import ElIcon from '@/ui/ElIcon'
import { useAuthStore } from '@/store/auth'
import { useProjectStore } from '@/store/project'
import { useUiStore } from '@/store/ui'
import { projectAllApi } from '@/api/project'

/**
 * 顶栏：左侧折叠按钮 + 面包屑（应用 / 模块）+ 全局项目选择；
 * 右侧主题开关、消息铃铛、用户下拉。
 * 对齐参考模板：不保留模块页签、全局搜索按钮与「新建」下拉。
 */
export default function Topbar({ appKey, moduleKey, notifyCount }) {
  const navigate = useNavigate()
  const location = useLocation()
  const isProfilePage = location.pathname.startsWith('/profile')
  const app = getApp(appKey)
  const user = useAuthStore((s) => s.user)
  const logout = useAuthStore((s) => s.logout)
  const { projectId, projectName, setProject, ensureProject } = useProjectStore()
  const [projects, setProjects] = useState([])

  const theme = useUiStore((s) => s.theme)
  const toggleTheme = useUiStore((s) => s.toggleTheme)
  const tableDensity = useUiStore((s) => s.tableDensity)
  const toggleTableDensity = useUiStore((s) => s.toggleTableDensity)
  const collapsed = useUiStore((s) => s.sidebarCollapsed)
  const toggleSidebar = useUiStore((s) => s.toggleSidebar)

  // 项目切换器只在「项目详情 / 项目内工作项」显示；全局台账 / 预算 / 全局工作项 / 项目列表不显示
  const isProjectDetail = appKey === 'project' && location.pathname.startsWith('/projects/')
  const showProjectSwitcher = isProjectDetail || appKey === 'test'
  const activeModule = app.modules.find((m) => m.key === moduleKey)

  const detailProjectId = isProjectDetail ? location.pathname.split('/')[2] : null

  useEffect(() => {
    if (!showProjectSwitcher) return
    projectAllApi()
      .then((r) => {
        const list = (r?.data || r || []).filter((p) => p.projectId)
        setProjects(list)
        // 直接打开 /刷新 /projects/:id 时，把顶栏切换器同步为当前路由项目
        if (detailProjectId) {
          const hit = list.find((p) => String(p.projectId) === String(detailProjectId))
          if (hit) {
            setProject(hit.projectId, hit.projectName)
            return
          }
        }
        ensureProject(list)
      })
      .catch(() => {})
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [appKey, showProjectSwitcher, detailProjectId])

  return (
    <>
    <div className="pm-topbar">
      {/* 左：折叠 + 面包屑 + 项目选择 */}
      <div className="flex h-full min-w-0 items-center gap-3">
        <button
          onClick={toggleSidebar}
          className="pm-topbar-iconbtn"
          title={collapsed ? '展开侧边栏' : '折叠侧边栏'}
        >
          <ElIcon name={collapsed ? 'Expand' : 'Fold'} size={17} />
        </button>

        <div className="pm-topbar-crumb">
          {isProfilePage ? (
            <>
              <span>个人中心</span>
              <span className="sep">/</span>
              <span className="current">
                {location.pathname === '/profile/files' ? '我的文件' : '个人资料'}
              </span>
            </>
          ) : (
            <>
              <span>管理后台</span>
              <span className="sep">/</span>
              <span>{app.label}</span>
              {activeModule && (
                <>
                  <span className="sep">/</span>
                  <span className="current">{activeModule.label}</span>
                </>
              )}
            </>
          )}
        </div>

        {showProjectSwitcher && (
          <Dropdown
            align="left"
            className="flex shrink-0 items-center"
            menuClassName="min-w-[240px]"
            button={
              <button className="pm-topbar-proj">
                {projectId ? (
                  <ProjectIcon name={projectName} seed={projectId} size={22} />
                ) : (
                  <ElIcon name="Folder" size={15} className="text-ink-4" />
                )}
                <span className="max-w-[220px] truncate">{projectName || '选择项目'}</span>
                <ElIcon name="ArrowDown" size={12} className="text-ink-4" />
              </button>
            }
            items={projects.map((p) => ({
              key: p.projectId,
              label: (
                <span className="flex min-w-0 items-center gap-2">
                  <ProjectIcon name={p.projectName} seed={p.projectId} size={20} />
                  <span className="truncate">{p.projectName}</span>
                </span>
              ),
              checked: p.projectId === projectId,
              onClick: () => {
                setProject(p.projectId, p.projectName)
                if (isProjectDetail && String(p.projectId) !== String(detailProjectId)) {
                  navigate(`/projects/${p.projectId}${location.search}`)
                }
              },
            }))}
          />
        )}
      </div>

      {/* 右：主题 / 铃铛 / 用户 */}
      <div className="flex shrink-0 items-center gap-1">
        <button
          onClick={toggleTableDensity}
          className="pm-topbar-iconbtn"
          title={tableDensity === 'compact' ? '切换为宽松表格' : '切换为紧凑表格'}
          aria-label="切换表格密度"
        >
          {tableDensity === 'compact' ? <Rows3 size={17} strokeWidth={1.9} /> : <Rows2 size={17} strokeWidth={1.9} />}
        </button>
        <button
          onClick={toggleTheme}
          className="pm-topbar-iconbtn"
          title={theme === 'dark' ? '切换浅色' : '切换暗色'}
        >
          <ElIcon name={theme === 'dark' ? 'Sunny' : 'Moon'} size={17} />
        </button>

        <Dropdown
          align="right"
          button={
            <button className="pm-topbar-iconbtn relative" title="消息通知">
              <ElIcon name="Bell" size={17} />
              {notifyCount > 0 && (
                <span className="absolute right-0.5 top-0.5 flex h-[15px] min-w-[15px] items-center justify-center rounded-full bg-danger px-1 text-[10px] leading-none text-white">
                  {notifyCount > 99 ? '99+' : notifyCount}
                </span>
              )}
            </button>
          }
          items={[
            { key: 'center', label: '消息中心', iconName: 'Message', onClick: () => navigate('/notify') },
            {
              key: 'read',
              label: '全部已读',
              iconName: 'Check',
              disabled: notifyCount === 0,
              onClick: () => {},
            },
          ]}
        />

        <Dropdown
          align="right"
          button={
            <button className="pm-topbar-user ml-1">
              <Avatar name={user?.nickName || '访客'} size={28} />
              <span className="max-w-[100px] truncate">{user?.nickName || '访客'}</span>
              <ElIcon name="ArrowDown" size={12} className="text-ink-4" />
            </button>
          }
          items={[
            { key: 'profile', label: '个人中心', iconName: 'User', onClick: () => navigate('/profile') },
            { key: 'settings', label: '系统设置', iconName: 'Setting', onClick: () => navigate('/system/settings') },
            { divider: true },
            {
              key: 'logout',
              label: '退出登录',
              iconName: 'SwitchButton',
              danger: true,
              onClick: async () => {
                await logout()
                navigate('/login')
              },
            },
          ]}
        />
      </div>
    </div>
    </>
  )
}
