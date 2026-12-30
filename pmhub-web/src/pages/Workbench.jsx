import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  CalendarClock,
  CircleAlert,
  FolderKanban,
  Plus,
  FileCheck2,
  ListChecks,
  ChevronRight,
} from 'lucide-react'
import { Page, PageHeader, Section, Button, Progress, Tag, Avatar, ProjectIcon, ProjectStatus, ApprovalStatus, EntityIcon, Empty, Loading } from '@/ui'
import { StatusBadge } from '@/pages/project/workItemUi'
import { projectListApi, projectStatisticsApi } from '@/api/project'
import { taskListApi, applyTodoApi, applyPageApi } from '@/api/task'
import { useAuthStore } from '@/store/auth'
import { fromNow } from '@/lib/format'
import { priorityOf } from '@/lib/constants'
import { cn } from '@/lib/cn'

export default function Workbench() {
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)
  const [loading, setLoading] = useState(true)
  const [projects, setProjects] = useState([])
  const [tasks, setTasks] = useState([])
  const [todos, setTodos] = useState([])
  const [recent, setRecent] = useState([])
  const [stats, setStats] = useState(null)

  useEffect(() => {
    Promise.all([
      projectListApi({ pageNum: 1, pageSize: 5, type: 'my' }),
      taskListApi({ pageNum: 1, pageSize: 6 }),
      applyTodoApi({ pageNum: 1, pageSize: 4 }),
      projectStatisticsApi(),
      applyPageApi({ pageNum: 1, pageSize: 5 }),
    ])
      .then(([p, t, td, s, ap]) => {
        setProjects(p?.list || [])
        setTasks(t?.list || [])
        setTodos(td?.list || [])
        setStats(s)
        setRecent(ap?.list || [])
      })
      .finally(() => setLoading(false))
  }, [])

  const hour = new Date().getHours()
  const hello = hour < 6 ? '夜深了' : hour < 11 ? '早上好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'

  const doing = projects.filter((p) => p.runStage === 1)
  const dueSoonProjectCount = Number(stats?.dueSoonProjectNum ?? 0)
  const overdueProjectCount = Number(stats?.overdueProjectNum ?? 0)

  const KPIS = [
    {
      label: '在研项目',
      value: doing.length,
      unit: '个',
      entity: 'project',
      entityTone: 'blue',
      extra: `共 ${stats?.projectNum ?? projects.length} 个项目`,
      onClick: () => navigate('/projects'),
    },
    {
      label: '待办审批',
      value: todos.length,
      unit: '条',
      entity: 'approval',
      entityTone: 'blue',
      extra: todos.length ? '点击前往处理' : '暂无待处理',
      onClick: () => navigate('/apply?tab=todo'),
    },
    {
      label: '近 3 天到期项目',
      value: dueSoonProjectCount,
      unit: '个',
      entity: 'deadline',
      entityTone: 'blue',
      extra: dueSoonProjectCount ? `${dueSoonProjectCount} 个项目即将到期` : '暂无到期项目',
      onClick: () => navigate('/projects?deadline=dueSoon'),
    },
    {
      label: '已逾期项目',
      value: overdueProjectCount,
      unit: '个',
      entity: 'overdue',
      entityTone: 'red',
      extra: overdueProjectCount ? '需要尽快关注' : '暂无逾期项目',
      onClick: () => navigate('/projects?deadline=overdue'),
    },
  ]

  
  return (
    <Page>
      <PageHeader
        title={`${hello}，${user?.nickName || '你好'}`}
        extra={
          <>
            <Button variant="default" icon={FileCheck2} onClick={() => navigate('/apply')}>
              发起申报
            </Button>
            <Button variant="primary" icon={Plus} onClick={() => navigate('/apply?new=1&type=PROJECT_APPLY')}>
              去申报新建项目
            </Button>
          </>
        }
      />

      {/* 指标卡 */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {KPIS.map((k) => (
          <button
            key={k.label}
            onClick={k.onClick}
            className="group pm-card px-4 py-3.5 text-left transition-colors duration-150 hover:border-brand-300"
          >
            <div className="flex items-center gap-3">
              <EntityIcon icon={k.entity} tone={k.entityTone} size={30} radius={6} />
              <div className="min-w-0">
                <div className="truncate text-xs leading-5 text-ink-3">{k.label}</div>
                <div className="mt-0.5">
                  <span className="tnum text-[22px] font-semibold leading-7 text-ink-1">
                    {loading ? '—' : k.value}
                  </span>
                  <span className="ml-1 text-xs text-ink-3">{k.unit}</span>
                </div>
              </div>
            </div>
            <div className="mt-2 truncate text-xs leading-5 text-ink-4">{k.extra}</div>
          </button>
        ))}
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1.55fr)_minmax(320px,1fr)]">
        <div className="space-y-4">
          {/* 我的项目 */}
          <Section
            title="我的项目"
            description={`${Math.min(projects.length, 4)} 个进行中的项目`}
            extra={
              <button
                onClick={() => navigate('/projects')}
                className="flex items-center gap-1 rounded-[4px] px-1.5 py-0.5 text-xs text-ink-3 transition-colors duration-200 hover:bg-brand-50 hover:text-brand-500"
              >
                全部项目 <ChevronRight size={13} />
              </button>
            }
            bodyClassName="p-0"
          >
            {loading ? (
              <Loading />
            ) : projects.length === 0 ? (
              <Empty text="还没有参与的项目" compact action={<Button onClick={() => navigate('/apply?new=1&type=PROJECT_APPLY')}>去申报新建项目</Button>} />
            ) : (
              <div className="divide-y divide-line-3">
                {projects.slice(0, 4).map((p) => (
                  <button
                    key={p.projectId}
                    onClick={() => navigate(`/projects/${p.projectId}`)}
                    className="flex w-full items-center gap-3 px-4 py-2.5 text-left transition-colors duration-150 hover:bg-surface-hover"
                  >
                    <ProjectIcon name={p.projectName} seed={p.projectId} size={26} />
                    <span className="min-w-0 flex-1">
                      <span className="flex items-center gap-2">
                        <span className="truncate text-sm font-medium text-ink-1">{p.projectName}</span>
                        <ProjectStatus runStage={p.runStage} label={p.runStageName} />
                      </span>
                      <span className="mt-1.5 flex items-center gap-2">
                        <Progress value={p.projectProcess} width={140} size="sm" />
                        <span className="text-2xs tabular-nums text-ink-4">
                          {Number(p.projectProcess || 0)}%
                        </span>
                      </span>
                    </span>
                    <Avatar name={p.leaderName || p.nickName} size={22} />
                  </button>
                ))}
              </div>
            )}
          </Section>

          {/* 我的任务 */}
          <Section
            title="待我处理的任务"
            extra={
              <button
                onClick={() => navigate('/work-items')}
                className="flex items-center gap-1 rounded-[4px] px-1.5 py-0.5 text-xs text-ink-3 transition-colors duration-200 hover:bg-brand-50 hover:text-brand-500"
              >
                任务列表 <ChevronRight size={13} />
              </button>
            }
            bodyClassName="p-0"
          >
            {loading ? (
              <Loading />
            ) : (
              <div className="divide-y divide-line-3">
                {tasks.slice(0, 5).map((t) => {
                  const pr = priorityOf(t.taskPriority)
                  return (
                    <button
                      key={t.taskId}
                      onClick={() => navigate(`/tasks?taskId=${t.taskId}`)}
                      className="flex w-full items-center gap-3 px-4 py-2.5 text-left transition-colors duration-150 hover:bg-surface-hover"
                    >
                      <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full border border-line-2">
                        {t.status === 2 && <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />}
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm text-ink-1">{t.taskName}</span>
                        <span className="mt-0.5 block truncate text-2xs text-ink-4">{t.projectName}</span>
                      </span>
                      <span className="hidden shrink-0 items-center gap-1 text-2xs sm:flex">
                        <span className={cn('h-1.5 w-1.5 rounded-full', pr.tone === 'danger' ? 'bg-red-500' : pr.tone === 'warning' ? 'bg-amber-500' : 'bg-brand-500')} />
                        <span className="text-ink-4">{pr.label}</span>
                      </span>
                      <StatusBadge status={t.status} />
                      <span className="w-[54px] shrink-0 text-right text-2xs tabular-nums text-ink-4">
                        {Number(t.taskProcess || 0)}%
                      </span>
                    </button>
                  )
                })}
                {tasks.length === 0 && <Empty text="暂无待处理任务" compact />}
              </div>
            )}
          </Section>
        </div>

        <div className="space-y-4">
          {/* 待办审批 */}
          <Section
            title="待办审批"
            extra={
              <button
                onClick={() => navigate('/apply?tab=todo')}
                className="text-[13px] font-medium text-brand-600 transition-colors hover:text-brand-700"
              >
                去处理
              </button>
            }
            bodyClassName="p-0"
          >
            {loading ? (
              <Loading />
            ) : todos.length === 0 ? (
              <Empty text="没有等你审批的单子" compact />
            ) : (
              <div className="divide-y divide-line-3">
                {todos.slice(0, 4).map((a) => (
                  <button
                    key={a.id}
                    onClick={() => navigate(`/apply/${a.id}`)}
                    className="block w-full px-4 py-2.5 text-left transition-colors duration-150 hover:bg-surface-hover"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-sm font-medium text-ink-1">{a.projectName}</span>
                      <Tag tone="warning">待{a.nodeName}</Tag>
                    </div>
                    <div className="mt-1 flex items-center justify-between text-xs text-ink-4">
                      <span className="truncate">{a.applicantName} · {a.applyNo}</span>
                      <span className="shrink-0 tnum">{fromNow(a.arriveAt)}</span>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </Section>

          {/* 最新申报 */}
          <Section
            title="最新申报"
            extra={
              <button
                onClick={() => navigate('/apply')}
                className="flex items-center gap-0.5 text-[13px] font-medium text-brand-600 transition-colors hover:text-brand-700"
              >
                全部申报 <ChevronRight size={13} />
              </button>
            }
            bodyClassName="p-0"
          >
            {loading ? (
              <Loading />
            ) : recent.length === 0 ? (
              <Empty text="暂无申报记录" compact />
            ) : (
              <div className="divide-y divide-line-3">
                {recent.slice(0, 5).map((a) => (
                  <button
                    key={a.id}
                    onClick={() => navigate(`/apply/${a.id}`)}
                    className="block w-full px-4 py-2.5 text-left transition-colors duration-150 hover:bg-surface-hover"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-sm font-medium text-ink-1">{a.projectName}</span>
                      <ApprovalStatus statusName={a.statusName} />
                    </div>
                    <div className="mt-1 flex items-center justify-between text-xs text-ink-4">
                      <span className="truncate">{a.applicantName || '—'} · {a.applyNo}</span>
                      <span className="shrink-0 tnum">{fromNow(a.createdAt)}</span>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </Section>

          {/* 快捷入口 */}
          <div className="pm-card p-5">
            <p className="text-[15px] font-semibold text-ink-1">常用入口</p>
            <div className="mt-3 grid grid-cols-2 gap-2">
              {[
                { label: '我的工作项', icon: ListChecks, to: '/work-items' },
                { label: '项目台账', icon: FolderKanban, to: '/ledger' },
                { label: '项目申报', icon: FileCheck2, to: '/apply' },
                { label: '提醒中心', icon: CircleAlert, to: '/notify' },
              ].map((x) => (
                <button
                  key={x.label}
                  onClick={() => navigate(x.to)}
                  className="flex items-center gap-2 rounded-[6px] border border-line-2 bg-surface-card px-3 py-2 text-[13px] text-ink-2 transition-colors duration-200 hover:border-brand-200 hover:bg-brand-50 hover:text-brand-500"
                >
                  <x.icon size={15} strokeWidth={1.9} className="text-ink-3" />
                  {x.label}
                  <ArrowRight size={13} strokeWidth={1.9} className="ml-auto text-ink-4" />
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
    </Page>
  )
}
