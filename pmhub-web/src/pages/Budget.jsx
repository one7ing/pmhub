import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ChevronRight, RefreshCw } from 'lucide-react'
import {
  Button,
  ColumnSettingsButton,
  DataTable,
  KpiStrip,
  ListView,
  Pagination,
  Progress,
  SearchInput,
  Select,
  Tag,
  ToolButton,
} from '@/ui'
import { useColumnPreferences } from '@/lib/useColumnPreferences'
import { useDeptOptions } from '@/lib/useDeptOptions'
import { expenseOverviewApi, expensePageByProjectApi } from '@/api/project'
import { fmtMoney } from '@/lib/format'

/**
 * 预算经费（汇总）：顶部 KPI 指标条 + 各项目预算执行表。
 * 数据范围与台账一致：ALL 全部 / COLLEGE 本部门 / SELF 本人参与项目。
 */
export default function Budget() {
  const navigate = useNavigate()
  const [kwInput, setKwInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [collegeId, setCollegeId] = useState(null)
  const [knownDepts, setKnownDepts] = useState([])
  const depts = useDeptOptions(knownDepts)

  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [overview, setOverview] = useState(null)
  const [refreshTick, setRefreshTick] = useState(0)

  useEffect(() => {
    const timer = window.setTimeout(() => setKeyword(kwInput.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [kwInput])

  useEffect(() => {
    setPage(1)
  }, [keyword, collegeId])

  const refresh = useCallback(() => setRefreshTick((t) => t + 1), [])

  useEffect(() => {
    let alive = true
    setLoading(true)
    expensePageByProjectApi({
      pageNum: page,
      pageSize,
      keyword: keyword || undefined,
      collegeId: collegeId || undefined,
    })
      .then((res) => {
        if (!alive) return
        const list = res?.list || []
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
  }, [page, pageSize, keyword, collegeId, refreshTick])

  useEffect(() => {
    let alive = true
    expenseOverviewApi()
      .then((res) => {
        if (alive) setOverview(res || null)
      })
      .catch(() => {
        if (alive) setOverview(null)
      })
    return () => {
      alive = false
    }
  }, [refreshTick])

  const fmtRate = (v) => (v === null || v === undefined ? '—' : `${Number(v).toFixed(1)}%`)

  const columns = useMemo(
    () => [
      {
        key: 'projectName',
        title: '项目',
        width: 280,
        hideable: false,
        render: (r) => (
          <div className="flex min-w-0 items-center gap-2">
            <div className="min-w-0">
              <div className="truncate text-[13px] font-medium text-ink-1" title={r.projectName}>
                {r.projectName}
              </div>
              <div className="mt-0.5 font-mono text-2xs text-ink-4">{r.projectCode || r.projectId}</div>
            </div>
            {r.overBudget && (
              <Tag tone="danger" className="shrink-0">
                超支
              </Tag>
            )}
          </div>
        ),
      },
      { key: 'collegeName', title: '所属部门', width: 130, ellipsis: true, render: (r) => <span className="block truncate text-xs text-ink-2" title={r.collegeName}>{r.collegeName || '—'}</span> },
      { key: 'budget', title: '预算', width: 130, align: 'right', render: (r) => <span className="text-xs tabular-nums text-ink-1">{fmtMoney(r.budget)}</span> },
      { key: 'spent', title: '已支出', width: 130, align: 'right', render: (r) => <span className="text-xs tabular-nums text-ink-1">{fmtMoney(r.spent)}</span> },
      {
        key: 'remain',
        title: '剩余',
        width: 130,
        align: 'right',
        render: (r) => (
          <span className={Number(r.remain) < 0 ? 'text-xs font-medium tabular-nums text-danger' : 'text-xs tabular-nums text-ink-1'}>
            {fmtMoney(r.remain)}
          </span>
        ),
      },
      {
        key: 'executeRate',
        title: '执行率',
        width: 170,
        render: (r) => {
          if (r.executeRate === null || r.executeRate === undefined) {
            return <span className="text-xs text-ink-4">—</span>
          }
          const v = Math.min(100, Math.max(0, Number(r.executeRate)))
          return (
            <div className="flex items-center gap-2">
              <Progress value={v} size="sm" tone={r.overBudget ? 'danger' : v >= 90 ? 'warning' : 'primary'} className="max-w-[92px]" />
              <span className={r.overBudget ? 'w-12 shrink-0 text-right text-xs font-medium tabular-nums text-danger' : 'w-12 shrink-0 text-right text-xs tabular-nums text-ink-3'}>
                {fmtRate(r.executeRate)}
              </span>
            </div>
          )
        },
      },
      {
        key: 'op',
        title: '操作',
        width: 104,
        align: 'right',
        hideable: false,
        render: (r) => (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation()
              navigate(`/projects/${r.projectId}?tab=budget`)
            }}
            className="inline-flex h-7 items-center gap-0.5 rounded-[4px] px-1.5 text-xs text-brand-600 hover:bg-brand-50"
          >
            进入预算 <ChevronRight size={14} />
          </button>
        ),
      },
    ],
    [navigate]
  )
  const { visibleColumns, hiddenKeys, toggleColumn, resetColumns, isHideable } = useColumnPreferences('budget', columns)

  const kpiItems = [
    { label: '项目数', value: overview ? overview.projectCount : '—', sub: '纳入预算汇总的项目' },
    { label: '预算总额', value: overview ? fmtMoney(overview.budgetTotal) : '—', sub: '各项目预算合计' },
    { label: '已支出总额', value: overview ? fmtMoney(overview.spentTotal) : '—', sub: '已登记支出合计' },
    { label: '剩余总额', value: overview ? fmtMoney(overview.remainTotal) : '—', sub: '预算 − 已支出', tone: overview && Number(overview.remainTotal) < 0 ? 'text-danger' : 'text-ink-1' },
    { label: '整体执行率', value: overview ? fmtRate(overview.executeRate) : '—', sub: '已支出 / 预算' },
    {
      label: '超支项目数',
      value: overview ? overview.overBudgetCount : '—',
      sub: '已支出大于预算',
      tone: overview?.overBudgetCount > 0 ? 'text-danger' : 'text-ink-1',
    },
  ]

  const hasFilter = !!keyword || !!collegeId

  return (
    <ListView
      title="预算经费"
      description="按项目汇总预算、已支出、剩余与执行率；管理员与部门负责人查看权限范围内的全部或本部门项目。"
    >
      <KpiStrip items={kpiItems} columns={6} className="mb-4" />

      <div className="overflow-hidden rounded-[8px] border border-line-3 bg-surface-card">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line-3 px-4 py-2.5">
          <h2 className="text-[14px] font-semibold text-ink-0">各项目预算执行</h2>
          <div className="flex flex-wrap items-center gap-2">
            <SearchInput value={kwInput} onChange={setKwInput} placeholder="搜索项目名称或编号" className="h-8 w-[190px]" />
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
            <ToolButton title="刷新" onClick={refresh}>
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
            </ToolButton>
          </div>
        </div>

        <DataTable
          columns={visibleColumns}
          data={rows}
          loading={loading}
          rowKey="projectId"
          onRowClick={(r) => navigate(`/projects/${r.projectId}?tab=budget`)}
          minWidth={960}
          emptyText={hasFilter ? '没有符合条件的项目' : '暂无可查看的项目预算'}
          empty={
            loading ? undefined : (
              <div className="flex flex-col items-center gap-2 py-14 text-center">
                <p className="text-sm text-ink-2">{hasFilter ? '没有符合条件的项目' : '暂无可查看的项目预算'}</p>
                <p className="text-xs text-ink-4">{hasFilter ? '调整筛选条件后再试' : '只有立项通过的项目会纳入预算汇总'}</p>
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