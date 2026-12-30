import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  ArchiveRestore,
  ChevronLeft,
  MoreHorizontal,
  Settings2,
  Star,
} from 'lucide-react'
import { Button, ConfirmModal, Dropdown, Empty, IconButton, Loading, ProjectIcon, ProjectStatus, toast } from '@/ui'
import {
  memberListApi,
  projectArchiveApi,
  projectCancelArchiveApi,
  projectCancelCollectApi,
  projectCollectApi,
  projectDeleteApi,
  projectDetailApi,
  projectLogApi,
} from '@/api/project'
import { taskExecutorApi, taskListApi } from '@/api/task'
import { fmtDate } from '@/lib/format'
import { cn } from '@/lib/cn'
import { useAuthStore } from '@/store/auth'
import ProjectOverview from './project/ProjectOverview'
import WorkItemView from './project/WorkItemView'
import ProjectLedgerPanel from './project/ProjectLedgerPanel'
import ProjectBudgetPanel from './project/ProjectBudgetPanel'
import ProjectReports from './project/ProjectReports'
import ProjectMembers from './project/ProjectMembers'
import ProjectFiles from './project/ProjectFiles'
import ProjectLogs from './project/ProjectLogs'
import ProjectFormDrawer from './project/ProjectFormDrawer'

const TABS = [
  { key: 'overview', label: '概览' },
  { key: 'tasks', label: '工作项' },
  { key: 'ledger', label: '台账' },
  { key: 'budget', label: '预算' },
  { key: 'reports', label: '报表' },
  { key: 'members', label: '成员' },
  { key: 'files', label: '文件' },
  { key: 'logs', label: '动态' },
]

const resolveTab = (sp) => {
  const t = sp.get('tab')
  if (TABS.some((x) => x.key === t)) return t
  if (sp.get('highlight')) return 'tasks'
  return 'overview'
}

/**
 * 项目详情（对标 ONES）：项目头部 + 8 个一级页签
 * 概览 / 工作项 / 台账 / 预算 / 报表 / 成员 / 文件 / 动态。
 * 页签与 URL `?tab=` 双向同步，支持刷新与浏览器前进后退。
 */
export default function ProjectDetail() {
  const { projectId } = useParams()
  const navigate = useNavigate()
  const [sp, setSp] = useSearchParams()
  const user = useAuthStore((s) => s.user)
  const [tab, setTab] = useState(() => resolveTab(sp))

  const [detail, setDetail] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(false)
  const [members, setMembers] = useState([])
  const [summaryTasks, setSummaryTasks] = useState([])
  const [recentLogs, setRecentLogs] = useState([])
  const [executors, setExecutors] = useState([])
  const [summaryTick, setSummaryTick] = useState(0)

  const [settingsOpen, setSettingsOpen] = useState(false)
  const [archiving, setArchiving] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)

  // URL 变化（点击页签 / 浏览器返回 / 外部跳转 ?tab=budget）时同步本地页签
  useEffect(() => {
    const next = resolveTab(sp)
    setTab((prev) => (prev === next ? prev : next))
  }, [sp])

  const loadDetail = useCallback(async () => {
    const fresh = await projectDetailApi(projectId)
    setDetail(fresh)
    return fresh
  }, [projectId])

  useEffect(() => {
    let alive = true
    setLoading(true)
    setLoadError(false)
    projectDetailApi(projectId)
      .then((d) => {
        if (alive) setDetail(d)
      })
      .catch(() => {
        if (alive) {
          setLoadError(true)
          setDetail(null)
        }
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [projectId])

  const reloadMembers = useCallback(() => {
    return memberListApi({ projectId, pageNum: 1, pageSize: 100 })
      .then((r) => setMembers(r?.list || []))
      .catch(() => {})
  }, [projectId])

  useEffect(() => {
    if (!projectId) return undefined
    let alive = true
    Promise.all([
      taskListApi({
        projectId,
        view: 'all',
        pageNum: 1,
        pageSize: 500,
        sortField: 'createdTime',
        sortOrder: 'desc',
      }).catch(() => ({ list: [] })),
      memberListApi({ projectId, pageNum: 1, pageSize: 100 }).catch(() => ({ list: [] })),
      projectLogApi({ projectId, pageNum: 1, pageSize: 8 }).catch(() => ({ list: [] })),
      taskExecutorApi(projectId).catch(() => []),
    ]).then(([taskRes, memberRes, logRes, execRes]) => {
      if (!alive) return
      setSummaryTasks(taskRes?.list || [])
      setMembers(memberRes?.list || [])
      setRecentLogs(logRes?.list || [])
      setExecutors(Array.isArray(execRes) ? execRes : execRes?.list || [])
    })
    return () => {
      alive = false
    }
  }, [projectId, summaryTick])

  const changeTab = (key) => {
    setTab(key)
    const next = new URLSearchParams(sp)
    next.set('tab', key)
    next.delete('highlight')
    setSp(next, { replace: true })
  }

  const refreshSummary = useCallback(() => setSummaryTick((t) => t + 1), [])

  /** 设置抽屉保存后：重新拉详情并刷新摘要数据（名称/负责人/阶段可能变化） */
  const handleSaved = useCallback(() => {
    loadDetail().catch(() => {})
    setSummaryTick((t) => t + 1)
  }, [loadDetail])

  const project = detail

  const toggleStar = async () => {
    if (!project) return
    try {
      if (project.collected) {
        await projectCancelCollectApi(projectId)
        toast.success('已取消收藏')
      } else {
        await projectCollectApi(projectId)
        toast.success('已收藏项目')
      }
      await loadDetail()
    } catch {
      /* 请求层已提示 */
    }
  }

  const archiveProject = async () => {
    setArchiving(true)
    try {
      await projectArchiveApi(projectId)
      await loadDetail()
      toast.success('项目已归档')
    } catch {
      /* 请求层已提示 */
    } finally {
      setArchiving(false)
    }
  }

  const cancelArchive = async () => {
    try {
      await projectCancelArchiveApi(projectId)
      await loadDetail()
      toast.success('已取消归档')
    } catch {
      /* 请求层已提示 */
    }
  }

  const deleteProject = async () => {
    try {
      await projectDeleteApi(projectId)
      setSettingsOpen(false)
      toast.success('项目已删除')
      navigate('/projects', { replace: true })
    } catch {
      /* 请求层已提示 */
    }
  }

  if (loading) {
    return (
      <div className="min-h-full bg-surface-page">
        <div className="border-b border-line-3 bg-surface-card px-6 py-5">
          <div className="mx-auto flex max-w-[1440px] items-center gap-3">
            <div className="h-10 w-10 animate-pulse rounded-[8px] bg-surface-subtle" />
            <div className="space-y-2">
              <div className="h-5 w-56 animate-pulse rounded bg-surface-subtle" />
              <div className="h-3 w-72 animate-pulse rounded bg-surface-subtle" />
            </div>
          </div>
        </div>
        <Loading text="正在加载项目…" />
      </div>
    )
  }

  if (loadError || !project) {
    return (
      <div className="min-h-full bg-surface-page">
        <div className="mx-auto max-w-[1440px] px-6 py-6">
          <div className="rounded-[8px] border border-line-3 bg-surface-card">
            <Empty
              text="项目加载失败或项目不存在"
              description="请检查项目是否已删除，或返回项目列表重新进入。"
              action={
                <Button variant="primary" onClick={() => navigate('/projects')}>
                  返回项目列表
                </Button>
              }
            />
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="min-h-full bg-surface-page">
      {/* 项目头部 */}
      <div className="border-b border-line-3 bg-surface-card">
        <div className="mx-auto w-full max-w-[1440px] px-6 pt-3">
          <button
            type="button"
            onClick={() => navigate('/projects')}
            className="mb-2 inline-flex items-center gap-0.5 text-xs text-ink-3 transition-colors hover:text-brand-600"
          >
            <ChevronLeft size={13} /> 全部项目
          </button>

          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="flex min-w-0 items-start gap-3">
              <ProjectIcon name={project.projectName} seed={project.projectId} size={38} />
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h1 className="truncate text-[20px] font-semibold leading-7 tracking-[-0.01em] text-ink-0">
                    {project.projectName}
                  </h1>
                  <ProjectStatus
                    runStage={project.runStage}
                    label={project.runStageName || (Number(project.runStage) === 3 ? '已结项' : Number(project.runStage) === 9 ? '已终止' : '进行中')}
                  />
                  <button
                    type="button"
                    onClick={toggleStar}
                    title={project.collected ? '取消收藏' : '收藏项目'}
                    className={cn(
                      'inline-flex h-6 w-6 items-center justify-center rounded transition-colors hover:bg-surface-hover',
                      project.collected ? 'text-[#FAAD14]' : 'text-ink-4 hover:text-ink-1'
                    )}
                  >
                    <Star size={15} strokeWidth={2} fill={project.collected ? '#FAAD14' : 'none'} />
                  </button>
                </div>
                <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-4">
                  <span>{project.collegeName || '未填写所属部门'}</span>
                  <span className="text-line-1">|</span>
                  <span>负责人 {project.leaderName || '—'}</span>
                  <span className="text-line-1">|</span>
                  <span>{members.length} 名成员</span>
                  <span className="text-line-1">|</span>
                  <span>
                    {fmtDate(project.closeBeginTime)} ~ {fmtDate(project.closeEndTime)}
                  </span>
                  {project.projectCode && (
                    <>
                      <span className="text-line-1">|</span>
                      <span className="font-mono">{project.projectCode}</span>
                    </>
                  )}
                </div>
              </div>
            </div>

            <div className="flex shrink-0 flex-wrap items-center gap-2">
              <Button variant="default" size="sm" icon={Settings2} onClick={() => setSettingsOpen(true)}>
                项目设置
              </Button>
              <Dropdown
                align="right"
                button={<IconButton icon={MoreHorizontal} tip="更多操作" />}
                items={[
                  Number(project.status) === 2
                    ? { key: 'unarchive', label: '取消归档', icon: ArchiveRestore, onClick: cancelArchive }
                    : { key: 'archive', label: '归档项目', disabled: archiving, onClick: archiveProject },
                  { divider: true },
                  { key: 'del', label: '删除项目', danger: true, onClick: () => setConfirmDelete(true) },
                ]}
              />
            </div>
          </div>

          {/* 一级页签 */}
          <div className="mt-3 flex flex-wrap items-center gap-1">
            {TABS.map((t) => {
              const active = tab === t.key
              const count =
                t.key === 'tasks' ? summaryTasks.length : t.key === 'members' ? members.length : undefined
              return (
                <button
                  key={t.key}
                  type="button"
                  onClick={() => changeTab(t.key)}
                  className={cn(
                    'relative flex h-10 items-center gap-1.5 px-3.5 text-[14px] transition-colors',
                    active ? 'font-semibold text-brand-600' : 'text-ink-2 hover:text-ink-0'
                  )}
                >
                  {t.label}
                  {count !== undefined && count > 0 && (
                    <span className={cn('text-2xs tabular-nums', active ? 'text-brand-500' : 'text-ink-4')}>
                      {count}
                    </span>
                  )}
                  {active && <span className="absolute inset-x-2.5 bottom-0 h-[2px] rounded-full bg-brand-500" />}
                </button>
              )
            })}
          </div>
        </div>
      </div>

      {/* 页签内容 */}
      <div className="mx-auto w-full max-w-[1440px] px-6 py-4">
        {tab === 'overview' && (
          <ProjectOverview
            project={project}
            tasks={summaryTasks}
            members={members}
            logs={recentLogs}
            onGoTab={changeTab}
          />
        )}

        {tab === 'tasks' && (
          <div className="rounded-[8px] border border-line-3 bg-surface-card px-4 pb-2 pt-1">
            <WorkItemView
              projectId={projectId}
              stages={project.stages || []}
              executors={executors}
              currentUserId={user?.userId}
              onSummaryChanged={refreshSummary}
            />
          </div>
        )}

        {tab === 'ledger' && (
          <ProjectLedgerPanel projectId={projectId} refreshKey={summaryTick} onGoBudget={() => changeTab('budget')} />
        )}

        {tab === 'budget' && <ProjectBudgetPanel projectId={projectId} refreshKey={summaryTick} />}

        {tab === 'reports' && <ProjectReports projectId={projectId} tasks={summaryTasks} />}

        {tab === 'members' && (
          <div className="rounded-[8px] border border-line-3 bg-surface-card px-4 pb-4 pt-3">
            <ProjectMembers
              projectId={projectId}
              project={project}
              members={members}
              tasks={summaryTasks}
              reloadMembers={reloadMembers}
            />
          </div>
        )}

        {tab === 'files' && (
          <div className="rounded-[8px] border border-line-3 bg-surface-card p-4">
            <ProjectFiles projectId={projectId} projectName={project.projectName} />
          </div>
        )}

        {tab === 'logs' && (
          <div className="rounded-[8px] border border-line-3 bg-surface-card px-4 pb-4 pt-3">
            <ProjectLogs projectId={projectId} />
          </div>
        )}
      </div>

      {/* 项目设置：复用项目列表同一抽屉（显式字段更新 / 归档 / 删除） */}
      <ProjectFormDrawer
        open={settingsOpen}
        onClose={() => setSettingsOpen(false)}
        project={project}
        onSaved={handleSaved}
        onArchive={async (p) => {
          if (Number(p?.status) === 2) await cancelArchive()
          else await archiveProject()
        }}
        onDelete={() => {
          setSettingsOpen(false)
          setConfirmDelete(true)
        }}
      />

      <ConfirmModal
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        title="删除项目"
        content={`确定删除项目「${project.projectName}」吗？删除后项目及其工作项将不再展示。`}
        danger
        confirmText="确认删除"
        onConfirm={deleteProject}
      />
    </div>
  )
}