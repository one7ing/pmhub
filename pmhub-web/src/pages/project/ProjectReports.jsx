import { useEffect, useMemo, useState } from 'react'
import { CheckCircle2 } from 'lucide-react'
import { BarChart, DonutChart, LineChart } from '@/ui'
import { burnDownApi } from '@/api/project'
import { TASK_STATUS, TASK_STATUS_OPTIONS } from '@/lib/constants'
import { cn } from '@/lib/cn'

function ReportCard({ title, description, children, className }) {
  return (
    <section className={cn('rounded-[8px] border border-line-3 bg-surface-card', className)}>
      <div className="flex items-baseline gap-2 border-b border-line-3 px-5 py-3.5">
        <h3 className="text-[14px] font-semibold text-ink-0">{title}</h3>
        {description && <span className="text-xs text-ink-4">{description}</span>}
      </div>
      <div className="px-4 py-4">{children}</div>
    </section>
  )
}

/**
 * 项目详情 →「报表」：状态分布（环图）、完成趋势（燃尽 / 累计折线）、成员负载（柱图）。
 */
export default function ProjectReports({ projectId, tasks = [] }) {
  const [burnDown, setBurnDown] = useState([])
  const [loadingBurn, setLoadingBurn] = useState(false)

  useEffect(() => {
    if (!projectId) return undefined
    let alive = true
    setLoadingBurn(true)
    burnDownApi(projectId)
      .then((res) => {
        if (!alive) return
        const list = Array.isArray(res) ? res : res?.list || []
        setBurnDown(list)
      })
      .catch(() => {
        if (alive) setBurnDown([])
      })
      .finally(() => {
        if (alive) setLoadingBurn(false)
      })
    return () => {
      alive = false
    }
  }, [projectId])

  const total = tasks.length
  const done = tasks.filter((t) => Number(t.status) === 2).length

  const statusData = useMemo(
    () =>
      [0, 1, 2].map((s) => ({
        name: TASK_STATUS[s]?.label || TASK_STATUS_OPTIONS.find((o) => Number(o.value) === s)?.label || '—',
        value: tasks.filter((t) => Number(t.status) === s).length,
      })),
    [tasks]
  )

  const workloadData = useMemo(() => {
    const map = new Map()
    tasks.forEach((t) => {
      if (Number(t.status) === 2) return
      const name = t.executor || '未指派'
      map.set(name, (map.get(name) || 0) + 1)
    })
    return Array.from(map.entries())
      .map(([name, value]) => ({ name, value }))
      .sort((a, b) => b.value - a.value)
      .slice(0, 10)
  }, [tasks])

  const burnData = useMemo(
    () =>
      burnDown.map((b) => ({
        name: String(b.date || '').slice(5),
        value: Number(b.unDoneTaskNum ?? b.value ?? 0),
      })),
    [burnDown]
  )

  // 无燃尽数据时：按创建日期统计累计工作项数
  const trendData = useMemo(() => {
    const map = new Map()
    tasks.forEach((t) => {
      if (!t.createdTime) return
      const day = String(t.createdTime).slice(5, 10)
      map.set(day, (map.get(day) || 0) + 1)
    })
    let acc = 0
    return Array.from(map.entries())
      .sort((a, b) => a[0].localeCompare(b[0]))
      .map(([name, n]) => {
        acc += n
        return { name, value: acc }
      })
  }, [tasks])

  if (total === 0) {
    return (
      <div className="rounded-[8px] border border-line-3 bg-surface-card px-6 py-14 text-center">
        <p className="text-sm text-ink-2">暂无工作项数据</p>
        <p className="mt-1 text-xs text-ink-4">在「工作项」页签新建需求、任务或缺陷后，这里会自动生成项目报表</p>
      </div>
    )
  }

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
        <ReportCard title="状态分布" description={`共 ${total} 个工作项，已完成 ${done} 个`}>
          <DonutChart data={statusData} height={220} centerLabel="工作项" />
        </ReportCard>

        <ReportCard
          title="完成趋势"
          description={burnData.length ? '剩余未完成工作项随时间变化' : '累计创建工作项随时间变化'}
        >
          {loadingBurn ? (
            <div className="flex h-[220px] items-center justify-center text-xs text-ink-4">加载中…</div>
          ) : burnData.length ? (
            <LineChart data={burnData} height={220} />
          ) : trendData.length ? (
            <LineChart data={trendData} height={220} />
          ) : (
            <div className="flex h-[220px] items-center justify-center text-xs text-ink-4">暂无趋势数据</div>
          )}
        </ReportCard>

        <ReportCard title="成员负载" description="按负责人统计未完成工作项 Top 10">
          {workloadData.length ? (
            <BarChart data={workloadData} height={220} />
          ) : (
            <div className="flex h-[220px] flex-col items-center justify-center gap-1 text-xs text-ink-4">
              <CheckCircle2 size={20} className="text-success" />
              所有工作项均已完成
            </div>
          )}
        </ReportCard>
      </div>
    </div>
  )
}