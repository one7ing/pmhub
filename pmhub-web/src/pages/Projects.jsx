import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { ArrowUpDown, ChevronRight, CircleAlert, Download, Pencil, Plus, RefreshCw, SearchX, Star, X } from 'lucide-react'
import {
  Button,
  ConfirmModal,
  DataTable,
  Dropdown,
  Input,
  Pagination,
  Progress,
  ProjectIcon,
  ProjectStatus,
  SearchInput,
  Select,
  ToolButton,
  toast,
} from '@/ui'
import { ColumnSettingsButton, ViewTabs } from '@/ui'
import { useColumnPreferences } from '@/lib/useColumnPreferences'
import { useDeptOptions } from '@/lib/useDeptOptions'
import {
  projectArchiveApi,
  projectCancelArchiveApi,
  projectCancelCollectApi,
  projectCollectApi,
  projectDeleteApi,
  projectExportApi,
  projectListApi,
  projectStageCountsApi,
} from '@/api/project'
import { PROJECT_VIEWS, runStageLabel } from '@/lib/constants'
import { fmtDate } from '@/lib/format'
import { cn } from '@/lib/cn'
import { useProjectStore } from '@/store/project'
import ProjectFormDrawer from './project/ProjectFormDrawer'
import { UserCell } from './project/workItemUi'

const SORT_ITEMS = [
  { label: '创建时间：新 → 旧', field: 'createdTime', order: 'desc' },
  { label: '创建时间：旧 → 新', field: 'createdTime', order: 'asc' },
  { label: '结束时间：近 → 远', field: 'closeEndTime', order: 'asc' },
  { label: '结束时间：远 → 近', field: 'closeEndTime', order: 'desc' },
  { label: '项目名称：A → Z', field: 'projectName', order: 'asc' },
]
const EMPTY_FILTERS = { keyword: '', leaderName: '', collegeId: null }
const DEADLINE_META = {
  overdue: {
    label: '已逾期项目',
    desc: '已超过结束时间，且尚未结项或终止',
    empty: '暂无已逾期项目',
    tone: 'border-red-200 bg-red-50 text-red-700',
  },
  dueSoon: {
    label: '近 3 天到期项目',
    desc: '将在 3 天内到期，且尚未结项或终止',
    empty: '暂无近 3 天到期项目',
    tone: 'border-amber-200 bg-amber-50 text-amber-700',
  },
}

/** 项目列表（对标 ONES）：视图页签带计数 + 搜索/负责人/部门/排序 + 列设置 + 导出。 */
export default function Projects() {
  const navigate = useNavigate()
  const setProject = useProjectStore((s) => s.setProject)
  const [sp, setSp] = useSearchParams()
  const locationKey = sp.toString()
  // 支持从工作台 KPI 携带 ?deadline=overdue|dueSoon 进入项目列表
  const deadlineParam = sp.get('deadline')
  const deadlineFilter = ['overdue', 'dueSoon'].includes(deadlineParam) ? deadlineParam : ''
  const deadlineMeta = deadlineFilter ? DEADLINE_META[deadlineFilter] : null

  const [viewTab, setViewTab] = useState('all')
  const [kwInput, setKwInput] = useState('')
  const [leaderInput, setLeaderInput] = useState('')
  const [filters, setFilters] = useState(EMPTY_FILTERS)
  const [sort, setSort] = useState({ field: 'createdTime', order: 'desc' })
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [counts, setCounts] = useState({})
  const [loading, setLoading] = useState(true)
  const [refreshTick, setRefreshTick] = useState(0)
  const [knownDepts, setKnownDepts] = useState([])
  const depts = useDeptOptions(knownDepts)

  const [drawer, setDrawer] = useState({ open: false, project: null })
  const [deleting, setDeleting] = useState(null)
  const [exporting, setExporting] = useState(false)

  useEffect(() => {
    const t = window.setTimeout(() => setFilters((f) => ({ ...f, keyword: kwInput.trim() })), 300)
    return () => window.clearTimeout(t)
  }, [kwInput])

  useEffect(() => {
    const t = window.setTimeout(() => setFilters((f) => ({ ...f, leaderName: leaderInput.trim() })), 300)
    return () => window.clearTimeout(t)
  }, [leaderInput])

  useEffect(() => {
    setPage(1)
  }, [viewTab, filters.keyword, filters.leaderName, filters.collegeId, sort.field, sort.order, deadlineFilter])

  const viewFilter = useMemo(() => PROJECT_VIEWS.find((v) => v.key === viewTab) || PROJECT_VIEWS[0], [viewTab])

  const baseFilters = useMemo(
    () => ({
      keyword: filters.keyword || undefined,
      leaderName: filters.leaderName || undefined,
      collegeId: filters.collegeId || undefined,
    }),
    [filters]
  )

  useEffect(() => {
    let alive = true
    setLoading(true)
    projectListApi({
      pageNum: page,
      pageSize,
      type: 'my',
      ...baseFilters,
      runStage: viewFilter.runStage,
      deadlineStatus: deadlineFilter || undefined,
      sortField: sort.field,
      sortOrder: sort.order,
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
  }, [baseFilters, viewFilter.runStage, deadlineFilter, sort.field, sort.order, page, pageSize, refreshTick])

  useEffect(() => {
    let alive = true
    projectStageCountsApi({ type: 'my', ...baseFilters })
      .then((res) => {
        if (alive) setCounts(res || {})
      })
      .catch(() => {
        if (alive) setCounts({})
      })
    return () => {
      alive = false
    }
  }, [baseFilters, refreshTick])

  const openProject = (p) => {
    setProject(p.projectId, p.projectName)
    navigate(`/projects/${p.projectId}`)
  }

  const toggleCollect = async (row, e) => {
    e.stopPropagation()
    try {
      if (row.collected) {
        await projectCancelCollectApi(row.projectId)
        toast.success('已取消收藏')
      } else {
        await projectCollectApi(row.projectId)
        toast.success('已收藏项目')
      }
      setRefreshTick((t) => t + 1)
    } catch {
      /* 请求层已提示 */
    }
  }

  const toggleArchive = async (row) => {
    try {
      const cancel = Number(row.status) === 2
      if (cancel) {
        await projectCancelArchiveApi(row.projectId)
        toast.success('已取消归档')
      } else {
        await projectArchiveApi(row.projectId)
        toast.success('项目已归档')
      }
      // 抽屉内保留的是旧行对象，归档后同步状态，按钮才能切换为“取消归档”
      setDrawer((d) =>
        d.open && d.project?.projectId === row.projectId
          ? { ...d, project: { ...d.project, status: cancel ? 1 : 2, archived: cancel ? 0 : 1 } }
          : d
      )
      setRefreshTick((t) => t + 1)
    } catch {
      /* 请求层已提示 */
    }
  }

  const confirmDelete = async () => {
    if (!deleting) return
    try {
      await projectDeleteApi(deleting.projectId)
      toast.success('项目已删除')
      setDeleting(null)
      setRefreshTick((t) => t + 1)
    } catch {
      /* 请求层已提示 */
    }
  }

  const exportProjects = async () => {
    if (!total) return toast.warning('当前筛选条件下没有可导出的项目')
    setExporting(true)
    try {
      await projectExportApi({
        type: 'my',
        ...baseFilters,
        runStage: viewFilter.runStage,
        deadlineStatus: deadlineFilter || undefined,
        sortField: sort.field,
        sortOrder: sort.order,
      })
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
        title: '项目名称',
        sortable: true,
        hideable: false,
        width: 246,
        render: (p) => (
          <div className="flex min-w-0 items-center gap-2.5">
            <ProjectIcon name={p.projectName} seed={p.projectId} size={30} />
            <div className="min-w-0">
              <div className="flex min-w-0 items-center gap-1.5">
                <span className="truncate text-[14px] font-medium text-ink-1">{p.projectName}</span>
                {p.overdue && (
                  <span className="shrink-0 rounded bg-red-50 px-1 py-0.5 text-[11px] font-medium text-danger-fg">已逾期</span>
                )}
                              </div>
              <div className="mt-0.5 flex items-center gap-1.5 text-2xs text-ink-4">
                <span className="font-mono">{p.projectCode || p.prefix || p.projectId}</span>
                {p.collegeName && (
                  <>
                    <span>·</span>
                    <span className="truncate">{p.collegeName}</span>
                  </>
                )}
              </div>
            </div>
          </div>
        ),
      },
      {
        key: 'runStage',
        title: '状态',
        sortable: true,
        width: 88,
        render: (p) => (
          <ProjectStatus runStage={p.runStage} label={runStageLabel(p.runStage, p.runStageName)} />
        ),
      },
      { key: 'leaderName', title: '负责人', width: 96, render: (p) => <UserCell name={p.leaderName || p.nickName} /> },
      { key: 'collegeName', title: '所属部门', width: 94, ellipsis: true, render: (p) => <span className="block truncate text-xs text-ink-2" title={p.collegeName}>{p.collegeName || '—'}</span> },
      {
        key: 'closeEndTime',
        title: '起止时间',
        sortable: true,
        width: 178,
        render: (p) => {
          if (!p.closeBeginTime && !p.closeEndTime) return <span className="text-xs text-ink-4">—</span>
          return (
            <span className={cn('text-xs tabular-nums', p.overdue ? 'font-medium text-danger-fg' : 'text-ink-2')}>
              {fmtDate(p.closeBeginTime)} ~ {fmtDate(p.closeEndTime)}
            </span>
          )
        },
      },
      {
        key: 'progress',
        title: '项目进度',
        width: 122,
        render: (p) => {
          const v = Math.min(100, Math.max(0, Number(p.projectProcess || 0)))
          return (
            <div className="flex items-center gap-2">
              <Progress value={v} size="sm" tone={v >= 100 ? 'success' : 'primary'} className="max-w-[64px]" />
              <span className="w-9 shrink-0 text-right text-xs tabular-nums text-ink-3">{Math.round(v)}%</span>
            </div>
          )
        },
      },
      {
        key: 'taskCount',
        title: '工作项',
        width: 94,
        render: (p) => (
          <span className="text-xs tabular-nums text-ink-2">
            {p.taskCount ?? 0} 项
            {Number(p.finishRate) > 0 && <span className="ml-1 text-2xs text-ink-4">完成 {p.finishRate}%</span>}
          </span>
        ),
      },
      {
        key: 'op',
        title: '操作',
        width: 98,
        align: 'right',
        hideable: false,
        render: (p) => (
          <div className="flex items-center justify-end gap-0.5" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              onClick={(e) => toggleCollect(p, e)}
              title={p.collected ? '取消收藏' : '收藏项目'}
              className={cn(
                'inline-flex h-7 w-7 items-center justify-center rounded-[4px] transition-colors hover:bg-surface-subtle',
                p.collected ? 'text-[#FAAD14]' : 'text-ink-4 hover:text-ink-1'
              )}
            >
              <Star size={15} strokeWidth={2} fill={p.collected ? '#FAAD14' : 'none'} />
            </button>
            <button
              type="button"
              onClick={() => setDrawer({ open: true, project: p })}
              title="编辑项目"
              className="inline-flex h-7 w-7 items-center justify-center rounded-[4px] text-ink-4 transition-colors hover:bg-surface-subtle hover:text-brand-600"
            >
              <Pencil size={14} />
            </button>
            <button
              type="button"
              onClick={() => openProject(p)}
              title="进入项目"
              className="inline-flex h-7 w-7 items-center justify-center rounded-[4px] text-ink-4 transition-colors hover:bg-surface-subtle hover:text-brand-600"
            >
              <ChevronRight size={16} />
            </button>
          </div>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    []
  )
  const { visibleColumns, hiddenKeys, toggleColumn, resetColumns, isHideable } = useColumnPreferences('projects', columns)

  const hasFilter =
    !!filters.keyword || !!filters.leaderName || !!filters.collegeId

  const viewItems = PROJECT_VIEWS.map((v) => ({ key: v.key, label: v.label, count: counts[v.key] }))

  const updateDeadlineParam = (value) => {
    const next = new URLSearchParams(sp)
    if (value) next.set('deadline', value)
    else next.delete('deadline')
    setSp(next, { replace: true })
  }

  const resetFilters = () => {
    setKwInput('')
    setLeaderInput('')
    setFilters(EMPTY_FILTERS)
    updateDeadlineParam('')
  }

  const emptyTitle = deadlineMeta
    ? deadlineMeta.empty
    : hasFilter || viewTab !== 'all'
      ? '没有符合条件的项目'
      : '还没有项目'
  const emptyDesc = deadlineMeta
    ? '当前没有符合该到期状态的项目，清除筛选后可查看全部项目'
    : hasFilter || viewTab !== 'all'
      ? '调整筛选条件或切换视图后再试'
      : '点击「去申报新建项目」发起项目申报，审批通过后自动立项'

  return (
    <div className="min-h-full bg-surface-page">
      <div className="mx-auto w-full max-w-[1440px] px-6 py-5">
        <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
          <div>
            <h1 className="text-[20px] font-semibold leading-7 tracking-[-0.01em] text-ink-0">项目</h1>
            <p className="mt-1 text-[13px] text-ink-3">查看你负责与参与的项目；进入项目后管理概览、工作项、台账、预算与报表。</p>
          </div>
          <Button variant="primary" icon={Plus} onClick={() => navigate('/apply?new=1&type=PROJECT_APPLY')}>
            去申报新建项目
          </Button>
        </div>

        {deadlineMeta && (
          <div className={cn('mb-3 flex flex-wrap items-center justify-between gap-2 rounded-[8px] border px-4 py-2.5 text-[13px]', deadlineMeta.tone)}>
            <div className="flex min-w-0 items-center gap-2">
              <CircleAlert size={15} className="shrink-0" />
              <span className="shrink-0 whitespace-nowrap font-medium">{deadlineMeta.label}</span>
              <span className="opacity-80">{deadlineMeta.desc}</span>
            </div>
            <button
              type="button"
              onClick={() => updateDeadlineParam('')}
              className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-[4px] px-2 py-1 text-xs font-medium transition-colors hover:bg-black/5"
            >
              <X size={13} /> 清除筛选
            </button>
          </div>
        )}

        <div className="overflow-hidden rounded-[8px] border border-line-3 bg-surface-card">
          {/* 视图页签 + 工具条 */}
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
                value={filters.collegeId}
                onChange={(v) => setFilters((f) => ({ ...f, collegeId: v ? Number(v) : null }))}
                options={depts}
                placeholder="全部部门"
              />
              {hasFilter && (
                <Button variant="ghost" size="sm" onClick={resetFilters}>
                  清空
                </Button>
              )}
              {deadlineFilter && (
                <Button variant="ghost" size="sm" onClick={() => updateDeadlineParam('')}>
                  清除到期筛选
                </Button>
              )}
              <Dropdown
                align="right"
                button={
                  <ToolButton title="排序">
                    <ArrowUpDown size={13} /> 排序
                  </ToolButton>
                }
                items={SORT_ITEMS.map((it) => ({
                  key: `${it.field}-${it.order}`,
                  label: it.label,
                  checked: sort.field === it.field && sort.order === it.order,
                  onClick: () => setSort({ field: it.field, order: it.order }),
                }))}
              />
              <ColumnSettingsButton
                columns={columns}
                hiddenKeys={hiddenKeys}
                onToggle={toggleColumn}
                onReset={resetColumns}
                isHideable={isHideable}
              />
              <ToolButton title="刷新列表" onClick={() => setRefreshTick((t) => t + 1)}>
                <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
              </ToolButton>
              <ToolButton title="导出当前筛选下的项目" onClick={exportProjects} disabled={exporting}>
                <Download size={14} /> 导出
              </ToolButton>
            </div>
          </div>

          <DataTable
            columns={visibleColumns}
            data={rows}
            loading={loading}
            rowKey="projectId"
            onRowClick={openProject}
            sort={sort}
            onSortChange={(s) => setSort({ field: s.key, order: s.order })}
            minWidth={1080}
            emptyText={emptyTitle}
            empty={
              loading ? undefined : (
                <div className="flex flex-col items-center gap-3 py-14 text-center">
                  <SearchX size={30} className="text-ink-4" />
                  <p className="text-sm text-ink-2">{emptyTitle}</p>
                  <p className="text-xs text-ink-4">{emptyDesc}</p>
                  {deadlineFilter ? (
                    <Button variant="default" size="sm" onClick={() => updateDeadlineParam('')}>
                      清除筛选
                    </Button>
                  ) : hasFilter || viewTab !== 'all' ? (
                    <Button variant="default" size="sm" onClick={() => { resetFilters(); setViewTab('all') }}>
                      清空筛选
                    </Button>
                  ) : (
                    <Button variant="primary" size="sm" icon={Plus} onClick={() => navigate('/apply?new=1&type=PROJECT_APPLY')}>
                      去申报新建项目
                    </Button>
                  )}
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
      </div>

      <ProjectFormDrawer
        open={drawer.open}
        project={drawer.project}
        depts={depts}
        onClose={() => setDrawer({ open: false, project: null })}
        onSaved={() => setRefreshTick((t) => t + 1)}
        onArchive={toggleArchive}
        onDelete={(p) => {
          setDrawer({ open: false, project: null })
          setDeleting(p)
        }}
      />

      <ConfirmModal
        open={!!deleting}
        onClose={() => setDeleting(null)}
        title="删除项目"
        content={`确定删除项目「${deleting?.projectName || ''}」吗？删除后项目及其工作项将不再展示。`}
        danger
        confirmText="确认删除"
        onConfirm={confirmDelete}
      />
    </div>
  )
}