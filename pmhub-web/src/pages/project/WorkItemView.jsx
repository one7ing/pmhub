import { useCallback, useEffect, useMemo, useState } from 'react'
import { ArrowUpDown, Plus, RefreshCw, Trash2 } from 'lucide-react'
import {
  Button,
  ConfirmModal,
  Pagination,
  SearchInput,
  Select,
  ToolButton,
  ViewTabs,
  toast,
} from '@/ui'
import { taskDeleteApi, taskListApi, taskTypeCountsApi } from '@/api/task'
import { PRIORITY_OPTIONS, TASK_STATUS_OPTIONS, WORK_ITEM_TYPE_TABS, WORK_ITEM_VIEWS } from '@/lib/constants'
import { cn } from '@/lib/cn'
import WorkItemTable, { WorkItemColumnSettings } from './WorkItemTable'
import WorkItemModal from './WorkItemModal'
import WorkItemDrawer from './WorkItemDrawer'

const SORT_ITEMS = [
  { label: '创建时间：新 → 旧', field: 'createdTime', order: 'desc' },
  { label: '创建时间：旧 → 新', field: 'createdTime', order: 'asc' },
  { label: '更新时间：新 → 旧', field: 'updatedTime', order: 'desc' },
  { label: '更新时间：旧 → 新', field: 'updatedTime', order: 'asc' },
  { label: '优先级：高 → 低', field: 'taskPriority', order: 'asc' },
  { label: '状态：未开始优先', field: 'status', order: 'asc' },
]

const EMPTY_FILTERS = { status: null, taskPriority: null, userId: null, projectStageId: null }
const toIdValue = (v) => (v === null || v === undefined || v === '' ? undefined : Number(v))

/**
 * 项目详情 →「工作项」页签：与全局工作项同一套表格 / 抽屉 / 弹窗，固定 projectId。
 * 固定视图 全部 / 我负责的 / 我创建的 + 类型子页签 全部/需求/任务/缺陷（计数）。
 */
export default function WorkItemView({ projectId, stages = [], executors = [], onSummaryChanged }) {
  const [view, setView] = useState('all')
  const [typeTab, setTypeTab] = useState('ALL')
  const [kwInput, setKwInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [filters, setFilters] = useState(EMPTY_FILTERS)
  const [sort, setSort] = useState({ field: 'createdTime', order: 'desc' })
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [viewCounts, setViewCounts] = useState({})
  const [typeCounts, setTypeCounts] = useState({})
  const [refreshTick, setRefreshTick] = useState(0)
  const [selectedIds, setSelectedIds] = useState(() => new Set())
  const [hiddenCols, setHiddenCols] = useState(() => {
    try {
      const raw = window.localStorage.getItem(`pmhub:wi-columns:${projectId}`)
      return raw ? JSON.parse(raw) : []
    } catch {
      return []
    }
  })
  const [drawerTaskId, setDrawerTaskId] = useState(null)
  const [modalOpen, setModalOpen] = useState(false)
  const [editingTask, setEditingTask] = useState(null)
  const [confirmDelete, setConfirmDelete] = useState(null)

  const filtersKey = JSON.stringify(filters)

  useEffect(() => {
    const timer = window.setTimeout(() => setKeyword(kwInput.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [kwInput])

  useEffect(() => {
    setPage(1)
  }, [view, typeTab, keyword, filtersKey, sort.field, sort.order])

  useEffect(() => {
    try {
      window.localStorage.setItem(`pmhub:wi-columns:${projectId}`, JSON.stringify(hiddenCols))
    } catch {
      /* 忽略存储失败 */
    }
  }, [projectId, hiddenCols])

  const refresh = useCallback(() => {
    setRefreshTick((t) => t + 1)
    onSummaryChanged?.()
  }, [onSummaryChanged])

  const commonParams = useMemo(
    () => ({
      projectId,
      keyword: keyword || undefined,
      status: filters.status ?? undefined,
      taskPriority: filters.taskPriority ?? undefined,
      userId: toIdValue(filters.userId),
      projectStageId: filters.projectStageId || undefined,
    }),
    [projectId, keyword, filters]
  )

  useEffect(() => {
    let alive = true
    setLoading(true)
    taskListApi({
      ...commonParams,
      view,
      workItemType: typeTab === 'ALL' ? undefined : typeTab,
      pageNum: page,
      pageSize,
      sortField: sort.field,
      sortOrder: sort.order,
    })
      .then((res) => {
        if (!alive) return
        setRows(res?.list || [])
        setTotal(Number(res?.total) || 0)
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
  }, [commonParams, view, typeTab, sort.field, sort.order, page, pageSize, refreshTick])

  useEffect(() => {
    let alive = true
    taskTypeCountsApi({ ...commonParams, view })
      .then((res) => {
        if (alive) setTypeCounts(res || {})
      })
      .catch(() => {
        if (alive) setTypeCounts({})
      })
    return () => {
      alive = false
    }
  }, [commonParams, view, refreshTick])

  useEffect(() => {
    let alive = true
    Promise.all(
      WORK_ITEM_VIEWS.map((v) =>
        taskTypeCountsApi({ ...commonParams, view: v.key })
          .then((r) => [v.key, Number(r?.total) || 0])
          .catch(() => [v.key, undefined])
      )
    ).then((pairs) => {
      if (!alive) return
      const next = {}
      pairs.forEach(([k, n]) => {
        if (n !== undefined) next[k] = n
      })
      setViewCounts(next)
    })
    return () => {
      alive = false
    }
  }, [commonParams, refreshTick])

  const executorOptions = useMemo(
    () => executors.map((u) => ({ label: u.nickName || u.userName || `用户 ${u.userId}`, value: Number(u.userId) })),
    [executors]
  )
  const stageOptions = useMemo(
    () => stages.map((s) => ({ label: s.stageName, value: s.stageId || s.id })),
    [stages]
  )

  const activeFilterCount = Object.values(filters).filter((v) => v !== null && v !== '' && v !== undefined).length

  const openCreate = () => {
    setEditingTask(null)
    setModalOpen(true)
  }
  const openEdit = (task) => {
    setDrawerTaskId(null)
    setEditingTask(task)
    setModalOpen(true)
  }
  const toggleSelect = (id, checked) => {
    setSelectedIds((prev) => {
      const next = new Set(prev)
      if (checked) next.add(id)
      else next.delete(id)
      return next
    })
  }
  const toggleAll = (checked) => {
    setSelectedIds(checked ? new Set(rows.map((r) => r.taskId)) : new Set())
  }
  const confirmBatchDelete = async () => {
    const ids = confirmDelete?.ids || []
    if (!ids.length) return
    try {
      await taskDeleteApi({ taskIdList: ids })
      toast.success(`已删除 ${ids.length} 个工作项`)
      setSelectedIds((prev) => {
        const next = new Set(prev)
        ids.forEach((id) => next.delete(id))
        return next
      })
      setConfirmDelete(null)
      refresh()
    } catch {
      /* 请求层已提示 */
    }
  }

  const viewItems = WORK_ITEM_VIEWS.map((v) => ({ key: v.key, label: v.label, count: viewCounts[v.key] }))
  const typeItems = WORK_ITEM_TYPE_TABS.map((t) => ({
    key: t.key,
    label: t.label,
    count: typeCounts[t.key === 'ALL' ? 'total' : t.key],
  }))

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line-3 px-1">
        <ViewTabs
          items={viewItems}
          value={view}
          onChange={(k) => {
            setView(k)
            setSelectedIds(new Set())
          }}
        />
        <div className="flex flex-wrap items-center gap-2 pb-2">
          <SearchInput value={kwInput} onChange={setKwInput} placeholder="搜索标题或编号" className="h-8 w-[176px]" />
          <Select
            className="w-[112px]"
            size="sm"
            value={filters.status}
            onChange={(v) => setFilters((f) => ({ ...f, status: v === null || v === undefined ? null : Number(v) }))}
            options={TASK_STATUS_OPTIONS}
            placeholder="全部状态"
          />
          <Select
            className="w-[112px]"
            size="sm"
            value={filters.taskPriority}
            onChange={(v) =>
              setFilters((f) => ({ ...f, taskPriority: v === null || v === undefined ? null : Number(v) }))
            }
            options={PRIORITY_OPTIONS}
            placeholder="优先级"
          />
          <Select
            className="w-[116px]"
            size="sm"
            value={filters.userId}
            onChange={(v) => setFilters((f) => ({ ...f, userId: v ?? null }))}
            options={executorOptions}
            placeholder="全部负责人"
          />
          <Select
            className="w-[112px]"
            size="sm"
            value={filters.projectStageId}
            onChange={(v) => setFilters((f) => ({ ...f, projectStageId: v || null }))}
            options={stageOptions}
            placeholder="全部阶段"
          />
          {activeFilterCount > 0 && (
            <Button variant="ghost" size="sm" onClick={() => setFilters(EMPTY_FILTERS)}>
              清空
            </Button>
          )}
          <WorkItemSortMenu sort={sort} onChange={setSort} />
          <WorkItemColumnSettings hiddenCols={hiddenCols} onChange={setHiddenCols} />
          <ToolButton title="刷新" onClick={refresh}>
            <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
          </ToolButton>
          <Button variant="primary" size="sm" icon={Plus} onClick={openCreate}>
            新建工作项
          </Button>
        </div>
      </div>

      {/* 类型子页签：全部 / 需求 / 任务 / 缺陷 */}
      <div className="flex flex-wrap items-center gap-1 border-b border-line-3 bg-[#fbfcfe] px-4 py-2">
        {typeItems.map((t) => {
          const active = typeTab === t.key
          return (
            <button
              key={t.key}
              type="button"
              onClick={() => {
                setTypeTab(t.key)
                setSelectedIds(new Set())
              }}
              className={cn(
                'inline-flex h-7 items-center gap-1 rounded-[6px] border px-2.5 text-xs transition-colors',
                active
                  ? 'border-brand-300 bg-brand-50 font-medium text-brand-600'
                  : 'border-transparent text-ink-2 hover:bg-surface-hover hover:text-ink-0'
              )}
            >
              {t.label}
              {t.count !== undefined && <span className="tabular-nums text-2xs opacity-80">{Number(t.count)}</span>}
            </button>
          )
        })}
      </div>

      {selectedIds.size > 0 && (
        <div className="flex items-center justify-between gap-3 border-b border-brand-100 bg-brand-50 px-4 py-2 text-xs text-brand-700">
          <span>
            已选择 <b className="tabular-nums">{selectedIds.size}</b> 项
            <button type="button" className="ml-3 text-brand-600 hover:underline" onClick={() => setSelectedIds(new Set())}>
              取消选择
            </button>
          </span>
          <Button
            variant="default"
            size="xs"
            icon={Trash2}
            className="text-danger hover:border-danger-border hover:bg-danger-bg hover:text-danger-fg"
            onClick={() => setConfirmDelete({ ids: Array.from(selectedIds) })}
          >
            批量删除
          </Button>
        </div>
      )}

      <WorkItemTable
        rows={rows}
        loading={loading}
        hiddenCols={hiddenCols}
        selectedIds={selectedIds}
        onToggleSelect={toggleSelect}
        onToggleAll={toggleAll}
        onRowClick={(row) => setDrawerTaskId(row.taskId)}
        onEdit={openEdit}
        onDelete={(row) => setConfirmDelete({ ids: [row.taskId] })}
        emptyText={keyword || activeFilterCount ? '没有符合条件的工作项' : '当前视图下还没有工作项'}
        emptyAction={
          <Button variant="primary" size="sm" icon={Plus} onClick={openCreate}>
            新建工作项
          </Button>
        }
      />

      {total > 0 && (
        <div className="border-t border-line-3 px-4">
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
      )}

      <WorkItemModal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        projectId={projectId}
        stages={stages}
        executors={executors}
        task={editingTask}
        defaultType={typeTab === 'ALL' ? 'TASK' : typeTab}
        onSaved={refresh}
      />

      <WorkItemDrawer
        open={!!drawerTaskId}
        taskId={drawerTaskId}
        onClose={() => setDrawerTaskId(null)}
        onEdit={openEdit}
        onDeleted={refresh}
        onChanged={refresh}
      />

      <ConfirmModal
        open={!!confirmDelete}
        onClose={() => setConfirmDelete(null)}
        title="删除工作项"
        content={
          confirmDelete?.ids?.length > 1
            ? `确定删除选中的 ${confirmDelete.ids.length} 个工作项吗？删除后不可在工作项列表中查看。`
            : '确定删除该工作项吗？删除后不可在工作项列表中查看。'
        }
        danger
        confirmText="确认删除"
        onConfirm={confirmBatchDelete}
      />
    </div>
  )
}

function WorkItemSortMenu({ sort, onChange }) {
  const [open, setOpen] = useState(false)
  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => setOpen((s) => !s)}
        className="inline-flex h-8 items-center gap-1 rounded-[6px] border border-line-1 bg-surface-card px-2.5 text-xs text-ink-2 transition-colors hover:border-brand-400 hover:text-brand-600"
      >
        <ArrowUpDown size={13} /> 排序
      </button>
      {open && (
        <>
          <div className="fixed inset-0 z-[90]" onClick={() => setOpen(false)} />
          <div className="absolute right-0 top-full z-[100] mt-1 w-[190px] rounded-[8px] border border-line-3 bg-surface-card p-1 shadow-pop">
            {SORT_ITEMS.map((it) => {
              const active = sort.field === it.field && sort.order === it.order
              return (
                <button
                  key={`${it.field}-${it.order}`}
                  type="button"
                  onClick={() => {
                    onChange({ field: it.field, order: it.order })
                    setOpen(false)
                  }}
                  className={cn(
                    'flex h-8 w-full items-center justify-between rounded-[4px] px-2.5 text-left text-sm transition-colors hover:bg-surface-hover',
                    active ? 'font-medium text-brand-600' : 'text-ink-1'
                  )}
                >
                  {it.label}
                </button>
              )
            })}
          </div>
        </>
      )}
    </div>
  )
}