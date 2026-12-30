import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Download, RefreshCw, Trash2, AlertTriangle } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  DataTable,
  CircleLabel,
  Select,
  Pagination,
  Modal,
  EntityIcon,
  Tabs,
  Tip,
  toast,
} from '@/ui'
import ProgressBar from '@/components/file/ProgressBar'
import {
  systemAsyncTaskPageApi,
  systemAsyncTaskSummaryApi,
  deleteAsyncTaskApi,
  asyncTaskResultApi,
} from '@/api/asyncTask'
import { downloadBlob } from '@/lib/download'
import { fmtDateTime } from '@/lib/format'

const ACTIVE_STATUS = new Set(['PENDING', 'RUNNING'])

const STATUS_META = {
  PENDING: { label: '排队中', icon: 'clockGray' },
  RUNNING: { label: '处理中', icon: 'running' },
  SUCCESS: { label: '已完成', icon: 'check' },
  PARTIAL: { label: '部分成功', icon: 'warn' },
  FAILED: { label: '失败', icon: 'cross' },
}

const SOURCE_LABEL = {
  system: '系统服务',
  project: '项目服务',
  workflow: '申报审批',
}

const CATEGORY_TABS = [
  { key: 'ALL', label: '全部' },
  { key: 'PROJECT_MANAGE', label: '项目管理' },
  { key: 'PROJECT_TASK', label: '项目任务' },
  { key: 'PROJECT_LEDGER', label: '项目台账' },
  { key: 'TEST_MANAGE', label: '测试管理' },
  { key: 'WORKFLOW_APPLY', label: '申报审批' },
  { key: 'SYSTEM_MANAGE', label: '系统管理' },
]

const BIZ_TYPE_LABEL = {
  PROJECT_EXPORT: '项目列表导出',
  TASK_EXPORT_ALL: '任务导出（全部）',
  TASK_EXPORT_SELECTED: '任务导出（选中）',
  TASK_IMPORT: '任务导入',
  LEDGER_EXPORT: '项目台账导出',
  TEST_CASE_EXPORT: '测试用例导出',
  TEST_CASE_IMPORT: '测试用例导入',
  TEST_PLAN_CASE_EXPORT: '计划用例导出',
  TEST_REPORT_EXPORT: '测试报告导出',
  APPLY_EXPORT: '申报列表导出',
  SYS_USER_EXPORT: '用户导出',
  SYS_ROLE_EXPORT: '角色导出',
  SYS_CONFIG_EXPORT: '参数导出',
  SYS_DICT_TYPE_EXPORT: '字典类型导出',
  SYS_DICT_DATA_EXPORT: '字典数据导出',
  SYS_POST_EXPORT: '岗位导出',
  SYS_OPERLOG_EXPORT: '操作日志导出',
  SYS_LOGININFOR_EXPORT: '登录日志导出',
}

const BIZ_TYPE_OPTIONS = Object.entries(BIZ_TYPE_LABEL).map(([value, label]) => ({ value, label }))
const STATUS_OPTIONS = Object.entries(STATUS_META).map(([value, meta]) => ({ value, label: meta.label }))

const EMPTY_SUMMARY = { total: 0, running: 0, success: 0, failed: 0, byCategory: [], degradedSources: [] }

function degradedText(sources = []) {
  const names = sources.map((s) => SOURCE_LABEL[s] || s).filter(Boolean)
  return names.length ? `${names.join('、')}暂不可用，已展示其余任务` : ''
}

/**
 * 系统管理 → 任务中心：聚合三服务异步任务，按业务分类汇总、查看进度、下载与删除。
 */
export default function TaskCenter() {
  const [summary, setSummary] = useState(EMPTY_SUMMARY)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [category, setCategory] = useState('ALL')
  const [status, setStatus] = useState('')
  const [bizType, setBizType] = useState('')
  const [loading, setLoading] = useState(true)
  const [listDegraded, setListDegraded] = useState([])
  const [summaryDegraded, setSummaryDegraded] = useState([])
  const [downloading, setDownloading] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const listInFlight = useRef(false)

  const loadSummary = useCallback(async () => {
    try {
      const data = await systemAsyncTaskSummaryApi()
      setSummary({ ...EMPTY_SUMMARY, ...(data || {}) })
      setSummaryDegraded(Array.isArray(data?.degradedSources) ? data.degradedSources : [])
    } catch {
      /* 汇总失败不阻塞列表展示，请求层已提示 */
    }
  }, [])

  const loadList = useCallback(
    async ({ silent = false, targetPage } = {}) => {
      if (silent && listInFlight.current) return
      listInFlight.current = true
      if (!silent) setLoading(true)
      try {
        const res = await systemAsyncTaskPageApi({
          pageNum: targetPage ?? page,
          pageSize,
          category: category === 'ALL' ? undefined : category,
          status: status || undefined,
          bizType: bizType || undefined,
        })
        setRows(Array.isArray(res?.list) ? res.list : [])
        setTotal(Number(res?.total) || 0)
        setListDegraded(Array.isArray(res?.degradedSources) ? res.degradedSources : [])
      } catch {
        if (!silent) {
          setRows([])
          setTotal(0)
        }
      } finally {
        listInFlight.current = false
        if (!silent) setLoading(false)
      }
    },
    [page, pageSize, category, status, bizType]
  )

  useEffect(() => {
    loadList()
  }, [loadList])

  useEffect(() => {
    loadSummary()
  }, [loadSummary])

  const hasActive = useMemo(() => rows.some((r) => ACTIVE_STATUS.has(r.status)), [rows])
  useEffect(() => {
    if (!hasActive) return undefined
    const timer = window.setInterval(() => {
      loadList({ silent: true })
      loadSummary()
    }, 2000)
    return () => window.clearInterval(timer)
  }, [hasActive, loadList, loadSummary])

  const refreshAll = async () => {
    await Promise.all([loadList(), loadSummary()])
  }

  const summaryStats = useMemo(
    () => [
      { key: 'total', label: '全部任务', value: Number(summary.total) || 0, icon: 'database', tone: 'blue' },
      { key: 'running', label: '运行中', value: Number(summary.running) || 0, icon: 'clock', tone: 'blue' },
      { key: 'success', label: '已完成', value: Number(summary.success) || 0, icon: 'file-check', tone: 'blue' },
      { key: 'failed', label: '失败', value: Number(summary.failed) || 0, icon: 'defect', tone: 'red' },
    ],
    [summary]
  )

  const categoryCounts = useMemo(() => {
    const map = {}
    ;(summary.byCategory || []).forEach((c) => {
      map[c.category] = Number(c.total) || 0
    })
    return map
  }, [summary])

  const categoryTabs = useMemo(
    () =>
      CATEGORY_TABS.map((t) => ({
        ...t,
        count: t.key === 'ALL' ? Number(summary.total) || 0 : categoryCounts[t.key] || 0,
      })),
    [categoryCounts, summary.total]
  )

  const degraded = useMemo(
    () => Array.from(new Set([...listDegraded, ...summaryDegraded])),
    [listDegraded, summaryDegraded]
  )

  const handleCategoryChange = (key) => {
    setCategory(key)
    setPage(1)
  }

  const handleDownload = async (task) => {
    if (downloading) return
    const isImportError = task.bizType === 'TASK_IMPORT' && (Number(task.failCount) > 0 || task.status === 'FAILED')
    const suffix = isImportError ? '-错误报告' : ''
    setDownloading({ id: task.id, percent: 0, indeterminate: true })
    try {
      const blob = await asyncTaskResultApi(task.id, task.source || 'project', ({ percent, indeterminate }) => {
        setDownloading((prev) =>
          prev && prev.id === task.id
            ? { ...prev, percent: percent ?? prev.percent, indeterminate: !!indeterminate }
            : prev
        )
      })
      downloadBlob(blob, `${task.taskName || '导出结果'}${suffix}.xlsx`)
      toast.success(isImportError ? '错误报告已开始下载，服务端文件已销毁' : '文件已开始下载，服务端结果文件已销毁')
      await Promise.all([loadList({ silent: true }), loadSummary()])
    } catch {
      /* 请求层已解析错误并提示 */
    } finally {
      setDownloading(null)
    }
  }

  const confirmDelete = async () => {
    if (!deleteTarget || deleting) return
    setDeleting(true)
    try {
      await deleteAsyncTaskApi(deleteTarget.source, deleteTarget.id)
      toast.success('任务已删除')
      setDeleteTarget(null)
      await Promise.all([loadList(), loadSummary()])
    } catch {
      /* 请求层已提示 */
    } finally {
      setDeleting(false)
    }
  }

  const columns = [
    {
      key: 'taskName',
      title: '任务名称',
      width: 170,
      render: (r) => (
        <div className="min-w-0">
          <div className="truncate text-[13px] font-medium text-ink-1" title={r.taskName}>
            {r.taskName || '未命名任务'}
          </div>
          {r.errorMessage && (
            <div className="mt-0.5 truncate text-2xs text-danger-fg" title={r.errorMessage}>
              {r.errorMessage}
            </div>
          )}
        </div>
      ),
    },
    {
      key: 'source',
      title: '来源服务',
      width: 76,
      render: (r) => <span className="text-xs text-ink-2">{SOURCE_LABEL[r.source] || r.source || '—'}</span>,
    },
    {
      key: 'bizType',
      title: '业务类型',
      width: 120,
      render: (r) => (
        <div className="min-w-0">
          <div className="truncate text-xs text-ink-2">{BIZ_TYPE_LABEL[r.bizType] || r.bizType || '—'}</div>
          <div className="mt-0.5 truncate font-mono text-2xs text-ink-4">{r.bizType}</div>
        </div>
      ),
    },
    {
      key: 'status',
      title: '状态',
      width: 78,
      render: (r) => {
        const meta = STATUS_META[r.status] || { label: r.statusName || r.status || '—', icon: 'info' }
        return <CircleLabel icon={meta.icon}>{r.statusName || meta.label}</CircleLabel>
      },
    },
    {
      key: 'progress',
      title: '进度',
      width: 166,
      render: (r) => {
        const active = ACTIVE_STATUS.has(r.status)
        const p = r.progress || {}
        if (active) {
          const indeterminate = !p.total || Number(p.total) <= 0
          return (
            <div className="w-full">
              <ProgressBar
                percent={p.percent || 0}
                indeterminate={indeterminate}
                size="sm"
                tone={r.status === 'PENDING' ? 'brand' : 'brand'}
              />
              <div className="mt-1 flex items-center justify-between text-2xs text-ink-4">
                <span>{p.stageName || (r.status === 'PENDING' ? '排队中' : '处理中')}</span>
                <span className="tabular-nums">{indeterminate ? '—' : `${p.percent || 0}%`}</span>
              </div>
            </div>
          )
        }
        const success = Number(r.successCount) || 0
        const fail = Number(r.failCount) || 0
        const totalCount = Number(r.totalCount) || 0
        if (r.status === 'FAILED') {
          return (
            <div className="w-full">
              <ProgressBar percent={100} tone="danger" size="sm" />
              <div className="mt-1 text-2xs text-danger-fg">
                {fail > 0 ? `失败 ${fail} 条` : '执行失败'}
              </div>
            </div>
          )
        }
        const text = fail > 0 ? `成功 ${success} 条 · 失败 ${fail} 条` : `成功 ${success || totalCount} 条`
        return (
          <div className="w-full">
            <ProgressBar percent={100} tone={r.status === 'PARTIAL' ? 'warning' : 'success'} size="sm" />
            <div className={r.status === 'PARTIAL' ? 'mt-1 text-2xs text-warning-fg' : 'mt-1 text-2xs text-success-fg'}>
              {text}
            </div>
          </div>
        )
      },
    },
    {
      key: 'createTime',
      title: '创建时间',
      width: 124,
      render: (r) => <span className="text-xs tabular-nums text-ink-3">{r.createTime ? fmtDateTime(r.createTime) : '—'}</span>,
    },
    {
      key: 'finishTime',
      title: '完成时间',
      width: 124,
      render: (r) => <span className="text-xs tabular-nums text-ink-3">{r.finishTime ? fmtDateTime(r.finishTime) : '—'}</span>,
    },
    {
      key: 'op',
      title: '操作',
      width: 116,
      align: 'right',
      render: (r) => {
        const active = ACTIVE_STATUS.has(r.status)
        const canDownload =
          !active &&
          r.destroyed !== 1 &&
          (['SUCCESS', 'PARTIAL'].includes(r.status) || (r.status === 'FAILED' && Number(r.failCount) > 0))
        const isDownloading = downloading?.id === r.id
        const canDelete = !active
        return (
          <div className="flex flex-col items-end gap-1">
            <div className="flex items-center justify-end gap-1">
              {canDownload && (
                <Button
                  size="xs"
                  variant="text"
                  icon={Download}
                  loading={isDownloading}
                  disabled={!!downloading && !isDownloading}
                  onClick={() => handleDownload(r)}
                >
                  {isDownloading ? '下载中' : r.status === 'FAILED' ? '错误报告' : '下载'}
                </Button>
              )}
              <Button
                size="xs"
                variant="text"
                icon={Trash2}
                className="text-danger hover:bg-red-50"
                disabled={!canDelete || deleting}
                title={!canDelete ? '运行中的任务不可删除' : undefined}
                onClick={() => setDeleteTarget(r)}
              >
                删除
              </Button>
            </div>
            {isDownloading && (
              <ProgressBar
                percent={downloading.percent || 0}
                indeterminate={downloading.indeterminate}
                size="sm"
                className="w-[120px]"
                showLabel
              />
            )}
          </div>
        )
      },
    },
  ]

  return (
    <Page>
      <PageHeader
        title="任务中心"
        description="统一查看项目管理、项目任务、项目台账、测试管理、申报审批与系统管理的导入导出任务进度和结果。"
        extra={
          <Button icon={RefreshCw} onClick={refreshAll} loading={loading}>
            刷新
          </Button>
        }
        tabs={<Tabs items={categoryTabs} value={category} onChange={handleCategoryChange} />}
      />

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {summaryStats.map((card) => (
          <div key={card.key} className="pm-card flex items-center gap-3 px-4 py-3">
            <EntityIcon icon={card.icon} tone={card.tone} size={32} radius={8} />
            <div className="min-w-0">
              <p className="truncate text-[13px] leading-5 text-ink-3">{card.label}</p>
              <p className="tnum mt-0.5 truncate text-[22px] font-semibold leading-7 text-ink-1">{card.value}</p>
            </div>
          </div>
        ))}
      </div>

      {degraded.length > 0 && (
        <Tip tone="warning" className="flex items-center gap-2">
          <AlertTriangle size={15} className="shrink-0 text-warning" />
          <span>{degradedText(degraded)}</span>
        </Tip>
      )}

      <Toolbar>
        <Select
          value={status || null}
          onChange={(v) => {
            setStatus(v || '')
            setPage(1)
          }}
          options={STATUS_OPTIONS}
          placeholder="全部状态"
          className="w-[136px]"
        />
        <Select
          value={bizType || null}
          onChange={(v) => {
            setBizType(v || '')
            setPage(1)
          }}
          options={BIZ_TYPE_OPTIONS}
          placeholder="全部业务类型"
          className="w-[190px]"
        />
        <span className="ml-auto text-xs text-ink-4">导出文件保留 24 小时，下载成功后服务端结果文件立即销毁</span>
      </Toolbar>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey={(r) => `${r.source}-${r.id}`}
          minWidth={960}
          columns={columns}
          emptyText="暂无异步任务"
          footer={
            <div className="px-3">
              <Pagination
                total={total}
                page={page}
                pageSize={pageSize}
                onChange={(p) => setPage(p)}
                onPageSizeChange={(s) => {
                  setPageSize(s)
                  setPage(1)
                }}
              />
            </div>
          }
        />
      </div>

      <Modal
        open={!!deleteTarget}
        onClose={() => !deleting && setDeleteTarget(null)}
        title="删除任务"
        width={440}
        footer={
          <>
            <Button variant="default" disabled={deleting} onClick={() => setDeleteTarget(null)}>
              取消
            </Button>
            <Button variant="danger" loading={deleting} onClick={confirmDelete}>
              确认删除
            </Button>
          </>
        }
      >
        <p className="py-1 text-sm leading-6 text-ink-2">
          确认删除任务「{deleteTarget?.taskName || '未命名任务'}」？删除后将同时清理任务记录与结果文件，无法恢复。
        </p>
      </Modal>
    </Page>
  )
}