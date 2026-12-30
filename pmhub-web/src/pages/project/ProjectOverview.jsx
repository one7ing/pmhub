import { ArrowRight, CheckCircle2, Clock, ListChecks } from 'lucide-react'
import { Avatar, AvatarGroup, Empty, Progress, ProjectStatus } from '@/ui'
import { fmtDate, fmtDateTime } from '@/lib/format'
import { cn } from '@/lib/cn'

const STATUS_META = [
  { key: 0, label: '未开始', color: '#a3a4a7' },
  { key: 1, label: '进行中', color: '#0064ff' },
  { key: 2, label: '已完成', color: '#12a150' },
]

function Card({ title, extra, children, className, bodyClassName }) {
  return (
    <section className={cn('rounded-[8px] border border-line-3 bg-surface-card', className)}>
      {(title || extra) && (
        <div className="flex h-12 items-center justify-between gap-3 border-b border-line-3 px-5">
          <h3 className="text-[14px] font-semibold text-ink-0">{title}</h3>
          {extra}
        </div>
      )}
      <div className={cn('p-5', bodyClassName)}>{children}</div>
    </section>
  )
}

function StatCard({ label, value, suffix, icon: Icon, tone = 'brand', hint }) {
  const toneCls = {
    brand: 'bg-brand-50 text-brand-600',
    success: 'bg-success-bg text-success-fg',
    danger: 'bg-danger-bg text-danger-fg',
    warning: 'bg-warning-bg text-warning-fg',
    default: 'bg-surface-subtle text-ink-3',
  }[tone]
  return (
    <div className="flex items-center justify-between rounded-[8px] border border-line-3 bg-surface-card px-5 py-4">
      <div className="min-w-0">
        <p className="text-xs text-ink-3">{label}</p>
        <p className="mt-1.5 flex items-baseline gap-1">
          <span className="font-num text-[26px] font-semibold leading-none tracking-tight text-ink-0">{value}</span>
          {suffix && <span className="text-xs text-ink-4">{suffix}</span>}
        </p>
        {hint && <p className="mt-1.5 truncate text-2xs text-ink-4">{hint}</p>}
      </div>
      <span className={cn('flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px]', toneCls)}>
        <Icon size={17} strokeWidth={1.9} />
      </span>
    </div>
  )
}

/**
 * 项目详情 →「概览」：ONES 风格的项目状态总览，
 * 包括完成情况、工作项分布、阶段进度、基础属性与成员。
 */
export default function ProjectOverview({ project, tasks = [], members = [], logs = [], onGoTab }) {
  const total = tasks.length
  const done = tasks.filter((t) => t.status === 2).length
  const doing = tasks.filter((t) => t.status === 1).length
  const rate = total ? Math.round((done / total) * 100) : 0

  const statusRows = STATUS_META.map((s) => ({
    ...s,
    count: tasks.filter((t) => t.status === s.key).length,
  }))

  const stages = project.stages || []

  const infoRows = [
    { label: '项目负责人', value: project.leaderName || project.nickName || '—' },
    { label: '开始日期', value: fmtDate(project.closeBeginTime) },
    { label: '结束日期', value: fmtDate(project.closeEndTime) },
    { label: '创建时间', value: fmtDate(project.createdTime) },
    { label: '所属部门', value: project.collegeName || '—' },
    { label: '项目编号', value: project.projectCode || project.prefix || '—' },
    { label: '申报单号', value: project.applyNo || '—' },
  ]

  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <div className="rounded-[8px] border border-line-3 bg-surface-card px-5 py-4">
          <div className="flex items-center justify-between">
            <p className="text-xs text-ink-3">项目总体进度</p>
            <ProjectStatus runStage={project.runStage} label={project.runStageName || (Number(project.runStage) === 3 ? '已结项' : Number(project.runStage) === 9 ? '已终止' : '进行中')} />
          </div>
          <div className="mt-2 flex items-baseline gap-2">
            <span className="font-num text-[26px] font-semibold leading-none text-ink-0">{rate}%</span>
            <span className="text-xs text-ink-4">已完成 {done} / {total} 个工作项</span>
          </div>
          <Progress value={rate} size="lg" className="mt-3" />
        </div>
        <StatCard label="工作项总数" value={total} suffix="项" icon={ListChecks} tone="brand" hint={`未开始 ${tasks.filter((t) => t.status === 0).length} 项`} />
        <StatCard label="进行中" value={doing} suffix="项" icon={Clock} tone="warning" hint="正在推进的工作项" />
        <StatCard label="已完成" value={done} suffix="项" icon={CheckCircle2} tone="success" hint={`完成率 ${rate}%`} />
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1fr)_340px]">
        <div className="min-w-0 space-y-4">
          <Card
            title="工作项分布"
            extra={
              <button
                type="button"
                onClick={() => onGoTab?.('tasks')}
                className="inline-flex items-center gap-1 text-xs text-brand-600 hover:text-brand-700"
              >
                查看工作项 <ArrowRight size={12} />
              </button>
            }
          >
            {total === 0 ? (
              <Empty compact text="还没有工作项" description="在工作项页签中新建第一个需求、任务或缺陷" />
            ) : (
              <div className="grid gap-x-10 gap-y-4 sm:grid-cols-2">
                {statusRows.map((s) => {
                  const pct = total ? Math.round((s.count / total) * 100) : 0
                  return (
                    <div key={s.key}>
                      <div className="flex items-center justify-between text-[13px]">
                        <span className="flex items-center gap-2 text-ink-2">
                          <span className="h-2 w-2 rounded-full" style={{ background: s.color }} />
                          {s.label}
                        </span>
                        <span className="tabular-nums text-ink-1">
                          <b className="font-medium">{s.count}</b>
                          <span className="ml-1.5 text-xs text-ink-4">{pct}%</span>
                        </span>
                      </div>
                      <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-surface-subtle">
                        <div
                          className="h-full rounded-full transition-[width] duration-500"
                          style={{ width: `${pct}%`, background: s.color }}
                        />
                      </div>
                    </div>
                  )
                })}
              </div>
            )}
          </Card>

          <Card title="阶段进度" extra={<span className="text-xs text-ink-4">共 {stages.length} 个阶段</span>}>
            {stages.length === 0 ? (
              <Empty compact text="还没有配置项目阶段" />
            ) : (
              <div className="space-y-3.5">
                {stages.map((stage) => {
                  const stageTasks = tasks.filter((t) => t.stageName === stage.stageName)
                  const stageDone = stageTasks.filter((t) => t.status === 2).length
                  // 阶段进度取阶段内工作项进度的平均值，支持 10%、50% 这类进行中的进度
                  const stageRate = stageTasks.length
                    ? Math.round(
                        stageTasks.reduce((sum, t) => {
                          const p = Number(t.status) === 2 ? 100 : Number(t.taskProcess) || 0
                          return sum + Math.max(0, Math.min(100, p))
                        }, 0) / stageTasks.length
                      )
                    : 0
                  return (
                    <div key={stage.stageId || stage.id} className="grid grid-cols-[24px_110px_minmax(0,1fr)_86px] items-center gap-3">
                      <span className="flex h-5 w-5 items-center justify-center rounded-full bg-surface-subtle text-2xs font-medium text-ink-3">
                        {stage.stageCode}
                      </span>
                      <span className="truncate text-[13px] text-ink-1" title={stage.stageName}>{stage.stageName}</span>
                      <Progress value={stageRate} size="sm" tone={stageRate === 100 ? 'success' : 'primary'} />
                      <span className="text-right text-xs tabular-nums text-ink-3">
                        {stageDone}/{stageTasks.length} · {stageRate}%
                      </span>
                    </div>
                  )
                })}
              </div>
            )}
          </Card>

          <Card
            title="最近动态"
            extra={
              <button
                type="button"
                onClick={() => onGoTab?.('logs')}
                className="inline-flex items-center gap-1 text-xs text-brand-600 hover:text-brand-700"
              >
                全部动态 <ArrowRight size={12} />
              </button>
            }
            bodyClassName="p-0"
          >
            {logs.length === 0 ? (
              <Empty compact text="暂无项目动态" />
            ) : (
              <ul className="divide-y divide-line-3">
                {logs.slice(0, 6).map((log, idx) => (
                  <li key={log.id || idx} className="flex items-start gap-2.5 px-5 py-3">
                    <Avatar name={log.operator || '系统'} size={24} />
                    <div className="min-w-0 flex-1">
                      <p className="text-[13px] leading-5 text-ink-1">
                        <span className="font-medium">{log.operator || '系统'}</span>
                        <span className="ml-1.5 text-ink-2">
                          {log.action || '更新了项目'}
                          {log.target ? `：${log.target}` : ''}
                        </span>
                      </p>
                      <p className="mt-0.5 text-2xs text-ink-4">{fmtDateTime(log.createdAt)}</p>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>

        <div className="space-y-4">
          <Card title="项目信息">
            <dl className="space-y-3">
              {infoRows.map((row) => (
                <div key={row.label} className="grid grid-cols-[84px_minmax(0,1fr)] items-start gap-3 text-[13px]">
                  <dt className="text-ink-3">{row.label}</dt>
                  <dd className="truncate text-ink-1" title={row.value}>{row.value}</dd>
                </div>
              ))}
            </dl>
            {project.description && (
              <div className="mt-4 border-t border-line-3 pt-3">
                <p className="mb-1 text-xs text-ink-3">项目简介</p>
                <p className="whitespace-pre-wrap text-[13px] leading-6 text-ink-2">{project.description}</p>
              </div>
            )}
          </Card>

          <Card
            title="项目成员"
            extra={<span className="text-xs text-ink-4">{members.length} 人</span>}
          >
            {members.length === 0 ? (
              <Empty compact text="还没有成员" />
            ) : (
              <>
                <div className="mb-3 flex items-center justify-between gap-3">
                  <AvatarGroup users={members} size={26} max={6} />
                  <button
                    type="button"
                    onClick={() => onGoTab?.('members')}
                    className="inline-flex items-center gap-1 text-xs text-brand-600 hover:text-brand-700"
                  >
                    管理成员 <ArrowRight size={12} />
                  </button>
                </div>
                <ul className="space-y-2">
                  {members.slice(0, 6).map((m) => (
                    <li key={m.userId} className="flex items-center justify-between gap-2">
                      <span className="flex min-w-0 items-center gap-2">
                        <Avatar name={m.nickName || m.userName} size={22} />
                        <span className="truncate text-[13px] text-ink-1">{m.nickName || m.userName}</span>
                      </span>
                      <span className="shrink-0 text-xs text-ink-4">{m.roleName || '成员'}</span>
                    </li>
                  ))}
                </ul>
              </>
            )}
          </Card>
        </div>
      </div>
    </div>
  )
}

