import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ChevronRight, Download, RefreshCw } from 'lucide-react'
import {
  Button,
  ColumnSettingsButton,
  DataTable,
  Input,
  KpiStrip,
  ListView,
  Pagination,
  Progress,
  ProjectStatus,
  SearchInput,
  Select,
  ToolButton,
  ViewTabs,
  toast,
} from '@/ui'
import { useColumnPreferences } from '@/lib/useColumnPreferences'
import { useDeptOptions } from '@/lib/useDeptOptions'
import { ledgerExportApi, ledgerPageApi, ledgerStatsApi } from '@/api/project'
import { PROJECT_VIEWS, runStageLabel } from '@/lib/constants'
import { fmtDate, fmtMoney, fmtPercent } from '@/lib/format'
import { UserCell } from './project/workItemUi'

const fmtRate = (v) => (v === null || v === undefined || v === '' ? '—' : fmtPercent(Number(v), 1))

/**
 * 项目台账（汇总）：按角色数据范围（ALL/COLLEGE/SELF）展示立项项目执行汇总。
 * KPI 条 + 视图页签 + 搜索/部门/负责人/阶段筛选 + 导出 + 列设置。
 */
export default function Ledger() {
  const navigate = useNavigate()
  const [viewTab, setViewTab] = useState('all')
  const [kwInput, setKwInput] = useState('')
  const [leaderInput, setLeaderInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [leaderName, setLeaderName] = useState('')
  const [collegeId, setCollegeId] = useState(null)
  const [knownDepts, setKnownDepts] = useState([])
  const depts = useDeptOptions(knownDepts)

  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [stats, setStats] = useState(null)
  const [counts, setCounts] = useState({})
  const [refreshTick, setRefreshTick] = useState(0)
  const [exporting, setExporting] = useState(false)

  useEffect(() => {
    const timer = window.setTimeout(() => setKeyword(kwInput.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [kwInput])

  useEffect(() => {
    const timer = window.setTimeout(() => setLeaderName(leaderInput.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [leaderInput])

  useEffect(() => {
    setPage(1)
  }, [viewTab, keyword, leaderName, collegeId])

  const viewFilter = useMemo(() => PROJECT_VIEWS.find((v) => v.key === viewTab) || PROJECT_VIEWS[0], [viewTab])

  const baseParams = useMemo(
    () => ({
      keyword: keyword || undefined,
      leaderName: leaderName || undefined,
      collegeId: collegeId || undefined,
    }),
    [keyword, leaderName, collegeId]
  )

  const refresh = useCallback(() => setRefreshTick((t) => t + 1), [])

  useEffect(() => {
    let alive = true
    setLoading(true)
    ledgerPageApi({ pageNum: page, pageSize, runStage: viewFilter.runStage, ...baseParams })
      .then((res) => {
        if (!alive) return
        const list = res?.list || res?.rows || []
        setRows(list)
        setTotal(Number(res?.total) || 0)
        setKnownDepts((prev) => {
          const next = [...prev]
          list.forEach((p) => {
            if (p.collegeId && !next.some((d) => String(d.collegeId) === String(p.collegeId))) {
              next.push({ collegeId: p.collegeId, collegeName: p.collegeName || String(p.collegeId) })
            }
          })
          return next.length === prev.length ? prev : next
        })
      })
      .catch(() => {
        if (!alive) return
        setRows([])
        setTotal(0)
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [viewFilter.runStage, baseParams, page, pageSize, refreshTick])

  useEffect(() => {
    let alive = true
    ledgerStatsApi()
      .then((res) => {
        if (alive) setStats(res || null)
      })
      .catch(() => {
        if (alive) setStats(null)
      })
    return () => {
      alive = false
    }
  }, [refreshTick])

  // 各视图计数：用每个视图的 total 回填（与列表同一套数据范围与筛选）
  useEffect(() => {
    let alive = true
    Promise.all(
      PROJECT_VIEWS.map((v) =>
        ledgerPageApi({ pageNum: 1, pageSize: 1, runStage: v.runStage, ...baseParams })
          .then((r) => [v.key, Number(r?.total) || 0])
          .catch(() => [v.key, undefined])
      )
    ).then((pairs) => {
      if (!alive) return
      const next = {}
      pairs.forEach(([k, n]) => {
        if (n !== undefined) next[k] = n
      })
      setCounts(next)
    })
    return () => {
      alive = false
    }
  }, [baseParams, refreshTick])

  const exportLedger = async () => {
    if (!total) return toast.warning('当前筛选条件下没有可导出的台账')
    setExporting(true)
    try {
      await ledgerExportApi({ runStage: viewFilter.runStage, ...baseParams })
      toast.success('导出任务已创建，可在异步任务中心下载')
    } catch {
      /* 请求层已提示 */
    } finally {
      setExporting(false)
    }
  }

  const columns = useMemo(
    () => [
      {
        key: 'projectName',
        title: '项目',
        width: 216,
        hideable: false,
        render: (r) => (
          <div className="min-w-0">
            <div className="truncate text-[13px] font-medium text-ink-1" title={r.projectName}>
              {r.projectName}
            </div>
            <div className="mt-0.5 font-mono text-2xs text-ink-4">{r.projectCode || '—'}</div>
          </div>
        ),
      },
      { key: 'leaderName', title: '负责人', width: 82, render: (r) => <UserCell name={r.leaderName} emptyText="—" /> },
      { key: 'collegeName', title: '所属部门', width: 86, ellipsis: true, render: (r) => <span className="block truncate text-xs text-ink-2" title={r.collegeName}>{r.collegeName || '—'}</span> },
            {
        key: 'budget',
        title: '预算 / 已支出',
        width: 132,
        render: (r) => (
          <div className="text-xs tabular-nums leading-5">
            <div className="text-ink-1">{fmtMoney(r.budget)}</div>
            <div className="text-2xs text-ink-4">已支出 {fmtMoney(r.spent)}</div>
          </div>
        ),
      },
      {
        key: 'executeRate',
        title: '执行率',
        width: 72,
        render: (r) => {
          const over = Number(r.budget) > 0 && Number(r.spent) > Number(r.budget)
          return (
            <span className={over ? 'text-xs font-medium tabular-nums text-danger' : 'text-xs tabular-nums text-ink-2'}>
              {r.budget > 0 ? fmtRate(r.executeRate) : '—'}
            </span>
          )
        },
      },
      {
        key: 'workItems',
        title: '工作项完成',
        width: 86,
        render: (r) => (
          <span className="text-xs tabular-nums text-ink-2">
            {Number(r.workItemDone) || 0}/{Number(r.workItemTotal) || 0}
          </span>
        ),
      },
      {
        key: 'progress',
        title: '完成度',
        width: 110,
        render: (r) => {
          const v = Math.min(100, Math.max(0, Number(r.progress ?? r.projectProcess ?? 0)))
          return (
            <div className="flex items-center gap-1.5">
              <Progress value={v} size="sm" tone={v >= 100 ? 'success' : 'primary'} className="max-w-[56px]" />
              <span className="w-8 shrink-0 text-right text-xs tabular-nums text-ink-3">{Math.round(v)}%</span>
            </div>
          )
        },
      },
      {
        key: 'runStage',
        title: '执行阶段',
        width: 84,
        render: (r) => (
          <ProjectStatus runStage={r.runStage} label={runStageLabel(r.runStage, r.runStageName)} />
        ),
      },
      {
        key: 'period',
        title: '起止时间',
        width: 164,
        render: (r) => {
          const begin = r.beginTime || r.closeBeginTime
          const end = r.endTime || r.planFinishTime || r.closeEndTime
          if (!begin && !end) return <span className="text-xs text-ink-4">—</span>
          return (
            <span className="text-xs tabular-nums text-ink-2">
              {fmtDate(begin)} ~ {fmtDate(end)}
            </span>
          )
        },
      },
      {
        key: 'op',
        title: '',
        width: 44,
        align: 'right',
        hideable: false,
        render: (r) => (
          <button
            type="button"
            title="查看项目台账"
            onClick={(e) => {
              e.stopPropagation()
              navigate(`/projects/${r.projectId}?tab=ledger`)
            }}
            className="inline-flex h-7 w-7 items-center justify-center rounded-[4px] text-ink-4 hover:bg-surface-subtle hover:text-brand-600"
          >
            <ChevronRight size={16} />
          </button>
        ),
      },
    ],
    [navigate]
  )
  const { visibleColumns, hiddenKeys, toggleColumn, resetColumns, isHideable } = useColumnPreferences('ledger', columns)

  const hasFilter = !!keyword || !!leaderName || !!collegeId
  const viewItems = PROJECT_VIEWS.map((v) => ({ key: v.key, label: v.label, count: counts[v.key] }))

  const kpiItems = [
    { label: '项目总数', value: stats ? stats.total : '—', sub: `进行中 ${stats?.doing ?? 0} · 已结项 ${stats?.finished ?? 0} · 已终止 ${stats?.terminated ?? 0}` },
    { label: '预算总额', value: stats ? fmtMoney(stats.budgetTotal) : '—', sub: `已支出 ${stats ? fmtMoney(stats.spentTotal) : '—'}` },
    {
      label: '整体预算执行率',
      value: stats ? fmtRate(stats.executeRate) : '—',
      sub: stats ? `超支项目 ${stats.overBudgetCount ?? 0} 个` : '',
      tone: stats?.overBudgetCount > 0 ? 'text-danger' : 'text-ink-1',
    },
    { label: '平均完成度', value: stats ? fmtRate(stats.overallProgress) : '—', sub: '按工作项完成情况估算' },
  ]

  return (
    <ListView
      title="项目台账"
      description="汇总你权限范围内的项目预算、工作项完成度与执行阶段；管理员与部门负责人可查看全部或本部门汇总。"
      extra={
        <Button variant="default" icon={Download} loading={exporting} onClick={exportLedger}>
          导出当前筛选
        </Button>
      }
    >
      <KpiStrip items={kpiItems} columns={4} className="mb-4" />

      <div className="overflow-hidden rounded-[8px] border border-line-3 bg-surface-card">
        <div className="flex flex-wrap items-center justify-between gap-x-3 border-b border-line-3 px-4">
          <ViewTabs items={viewItems} value={viewTab} onChange={setViewTab} />
          <div className="flex flex-wrap items-center gap-2 py-2">
            <SearchInput value={kwInput} onChange={setKwInput} placeholder="搜索项目名称或编号" className="h-8 w-[190px]" />
            <Input
              value={leaderInput}
              onChange={(e) => setLeaderInput(e.target.value)}
              placeholder="负责人"
              className="h-8 w-[104px]"
            />
            <Select
              className="w-[128px]"
              size="sm"
              value={collegeId}
              onChange={(v) => setCollegeId(v ? Number(v) : null)}
              options={depts}
              placeholder="全部部门"
            />
            {hasFilter && (
              <Button
                variant="ghost"
                size="sm"
                onClick={() => {
                  setKwInput('')
                  setLeaderInput('')
                  setCollegeId(null)
                }}
              >
                清空
              </Button>
            )}
            <ColumnSettingsButton
              columns={columns}
              hiddenKeys={hiddenKeys}
              onToggle={toggleColumn}
              onReset={resetColumns}
              isHideable={isHideable}
            />
            <ToolButton title="刷新台账" onClick={refresh}>
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
            </ToolButton>
          </div>
        </div>

        <DataTable
          columns={visibleColumns}
          data={rows}
          loading={loading}
          rowKey="projectId"
          onRowClick={(r) => navigate(`/projects/${r.projectId}?tab=ledger`)}
          minWidth={1090}
          emptyText={hasFilter || viewTab !== 'all' ? '没有符合条件的台账记录' : '暂无可查看的台账项目'}
          empty={
            loading ? undefined : (
              <div className="flex flex-col items-center gap-2 py-14 text-center">
                <p className="text-sm text-ink-2">{hasFilter || viewTab !== 'all' ? '没有符合条件的台账记录' : '暂无可查看的台账项目'}</p>
                <p className="text-xs text-ink-4">
                  {hasFilter || viewTab !== 'all' ? '调整筛选条件或切换视图后再试' : '只有立项通过的项目会出现在台账中'}
                </p>
              </div>
            )
          }
          footer={
            total > 0 ? (
              <div className="px-4">
                <Pagination
                  total={total}
                  page={page}
                  pageSize={pageSize}
                  onChange={setPage}
                  onPageSizeChange={(size) => {
                    setPageSize(size)
                    setPage(1)
                  }}
                  className="!py-2.5"
                />
              </div>
            ) : null
          }
        />
      </div>
    </ListView>
  )
}

export { fmtRate }