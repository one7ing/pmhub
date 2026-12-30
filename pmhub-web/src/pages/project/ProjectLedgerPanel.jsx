import { useCallback, useEffect, useState } from 'react'
import { ArrowRight, RefreshCw } from 'lucide-react'
import { Progress, ProjectStatus, Tag, ToolButton } from '@/ui'
import { ledgerDetailApi } from '@/api/project'
import { RUN_STAGE } from '@/lib/constants'
import { fmtDate, fmtMoney } from '@/lib/format'

const fmtRate = (v) => (v === null || v === undefined ? '—' : `${Number(v).toFixed(1)}%`)

/** 台账摘要单元 */
function SummaryItem({ label, children, wide = false }) {
  return (
    <div className={wide ? 'col-span-2' : 'min-w-0'}>
      <div className="text-2xs text-ink-4">{label}</div>
      <div className="mt-1 min-w-0 text-[13px] text-ink-1">{children}</div>
    </div>
  )
}

/**
 * 项目详情 →「台账」页签：只读展示项目执行摘要（进度 / 工作项完成 / 周期 / 预算与执行率）。
 * 去掉了中期检查、结项验收等审核类表单。
 */
export default function ProjectLedgerPanel({ projectId, refreshKey = 0, onGoBudget }) {
  const [detail, setDetail] = useState(null)
  const [loading, setLoading] = useState(true)
  const [tick, setTick] = useState(0)

  const reload = useCallback(() => setTick((t) => t + 1), [])

  useEffect(() => {
    if (!projectId) return undefined
    let alive = true
    setLoading(true)
    ledgerDetailApi(projectId)
      .then((res) => {
        if (alive) setDetail(res || null)
      })
      .catch(() => {
        if (alive) setDetail(null)
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [projectId, refreshKey, tick])

  if (loading && !detail) {
    return (
      <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <div key={i} className="h-28 animate-pulse rounded-[8px] bg-surface-subtle" />
        ))}
      </div>
    )
  }

  if (!detail) {
    return (
      <div className="rounded-[8px] border border-line-3 bg-surface-card px-6 py-12 text-center text-sm text-ink-3">
        暂无台账数据
      </div>
    )
  }

  const budget = Number(detail.budget) || 0
  const spent = Number(detail.spent) || 0
  const over = budget > 0 && spent > budget
  const workTotal = Number(detail.workItemTotal) || 0
  const workDone = Number(detail.workItemDone) || 0
  // 完成度只看工作项完成率，没有工作项就是 0%，不使用阶段默认进度兜底
  const progress = workTotal > 0
    ? Math.min(100, Math.max(0, Number(detail.progress ?? (workDone / workTotal) * 100)))
    : 0
  const stageMeta = RUN_STAGE[Number(detail.runStage)] || {}

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs text-ink-3">
          <span>台账为只读汇总，数据来源于项目基本信息、工作项与支出记录，随业务数据实时计算。</span>
        </div>
        <div className="flex items-center gap-2">
          {detail.canEdit && (
            <Tag tone="info" className="text-2xs">
              负责人 / 成员可维护项目
            </Tag>
          )}
          <ToolButton title="刷新台账摘要" onClick={reload}>
            <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
          </ToolButton>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        {/* 完成度 */}
        <section className="rounded-[8px] border border-line-3 bg-surface-card p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-[13px] font-semibold text-ink-0">项目完成度</h3>
            <ProjectStatus
              runStage={detail.runStage}
              label={detail.runStageName || stageMeta.label || '—'}
            />
          </div>
          <div className="mt-4 flex items-end justify-between">
            <span className="text-[28px] font-semibold leading-none tabular-nums text-ink-0">{Math.round(progress)}%</span>
            <span className="text-xs tabular-nums text-ink-3">
              工作项 {workDone}/{workTotal}
            </span>
          </div>
          <Progress value={progress} size="md" tone={progress >= 100 ? 'success' : 'primary'} className="mt-3" />
          <p className="mt-2 text-2xs text-ink-4">
            {workTotal > 0
              ? `已完成 ${workDone} 个工作项，完成率 ${((workDone / workTotal) * 100).toFixed(1)}%`
              : '项目下还没有工作项'}
          </p>
        </section>

        {/* 经费 */}
        <section className="rounded-[8px] border border-line-3 bg-surface-card p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-[13px] font-semibold text-ink-0">预算执行</h3>
            {over ? (
              <Tag tone="danger">已超支</Tag>
            ) : (
              <span className="text-xs tabular-nums text-ink-3">执行率 {fmtRate(detail.executeRate)}</span>
            )}
          </div>
          <div className="mt-4 grid grid-cols-2 gap-3">
            <div>
              <div className="text-2xs text-ink-4">预算经费</div>
              <div className="mt-0.5 text-[15px] font-medium tabular-nums text-ink-0">{fmtMoney(budget)}</div>
            </div>
            <div>
              <div className="text-2xs text-ink-4">已支出</div>
              <div className={over ? 'mt-0.5 text-[15px] font-medium tabular-nums text-danger' : 'mt-0.5 text-[15px] font-medium tabular-nums text-ink-0'}>
                {fmtMoney(spent)}
              </div>
            </div>
            <div>
              <div className="text-2xs text-ink-4">剩余</div>
              <div className={budget - spent < 0 ? 'mt-0.5 text-[13px] font-medium tabular-nums text-danger' : 'mt-0.5 text-[13px] font-medium tabular-nums text-ink-1'}>
                {fmtMoney(budget - spent)}
              </div>
            </div>
            <div>
              <div className="text-2xs text-ink-4">执行率</div>
              <div className="mt-0.5 text-[13px] font-medium tabular-nums text-ink-1">
                {budget > 0 ? fmtRate(detail.executeRate) : '—'}
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={onGoBudget}
            className="mt-3 inline-flex items-center gap-1 text-xs text-brand-600 hover:underline"
          >
            查看预算明细与支出记录 <ArrowRight size={12} />
          </button>
        </section>

        {/* 基础信息 */}
        <section className="rounded-[8px] border border-line-3 bg-surface-card p-4">
          <h3 className="text-[13px] font-semibold text-ink-0">项目信息</h3>
          <div className="mt-4 grid grid-cols-2 gap-x-4 gap-y-3">
            <SummaryItem label="项目负责人">{detail.leaderName || '—'}</SummaryItem>
            <SummaryItem label="所属部门">{detail.collegeName || '—'}</SummaryItem>
            <SummaryItem label="项目编号">
              <span className="font-mono text-xs">{detail.projectCode || '—'}</span>
            </SummaryItem>
            <SummaryItem label="开始日期">
              <span className="tabular-nums">{fmtDate(detail.beginTime)}</span>
            </SummaryItem>
            <SummaryItem label="结束日期">
              <span className="tabular-nums">{fmtDate(detail.endTime || detail.planFinishTime)}</span>
            </SummaryItem>
          </div>
        </section>
      </div>

      {detail.description && (
        <section className="rounded-[8px] border border-line-3 bg-surface-card p-4">
          <h3 className="text-[13px] font-semibold text-ink-0">项目简介</h3>
          <p className="mt-2 whitespace-pre-wrap text-[13px] leading-6 text-ink-2">{detail.description}</p>
        </section>
      )}
    </div>
  )
}