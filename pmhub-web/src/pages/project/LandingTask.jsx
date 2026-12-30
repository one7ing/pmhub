import { useEffect, useState } from 'react'
import { RefreshCw, RotateCw, AlertTriangle } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  DataTable,
  CircleLabel,
  Select,
  SearchInput,
  Pagination,
  ConfirmModal,
  toast,
} from '@/ui'
import { pageLandingTaskApi, retryLandingTaskApi } from '@/api/landing'
import { fmtDateTime } from '@/lib/format'

const STATUS_ICON = {
  0: 'clockAmber',
  1: 'check',
  2: 'cross',
}

const STATUS_OPTIONS = [
  { label: '待处理', value: 0 },
  { label: '成功', value: 1 },
  { label: '失败转人工', value: 2 },
]

const ACTION_OPTIONS = [
  { label: '立项', value: 'CREATE_PROJECT' },
  { label: '累加项目预算', value: 'UPDATE_PROJECT_BUDGET' },
]

export default function LandingTask() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [status, setStatus] = useState(null)
  const [postAction, setPostAction] = useState(null)
  const [keyword, setKeyword] = useState('')
  const [retrying, setRetrying] = useState(null)
  const [confirmRow, setConfirmRow] = useState(null)

  const load = (override = {}) => {
    setLoading(true)
    const queryStatus = 'status' in override ? override.status : status
    const queryAction = 'postAction' in override ? override.postAction : postAction
    const queryKeyword = 'keyword' in override ? override.keyword : keyword
    pageLandingTaskApi({
      pageNum: override.pageNum ?? page,
      pageSize: override.pageSize ?? pageSize,
      status: queryStatus,
      postAction: queryAction || undefined,
      keyword: queryKeyword || undefined,
    })
      .then((res) => {
        setRows(res?.list || [])
        setTotal(res?.total ?? 0)
      })
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    load({ pageNum: 1 })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [status, postAction])

  const retry = async (row) => {
    if (!row || Number(row.status) !== 2) return
    setRetrying(row.id)
    try {
      const okRes = await retryLandingTaskApi(row.id)
      if (okRes) {
        toast.success('已重新提交落地，稍后刷新查看结果')
      } else {
        toast.error('重新提交落地失败，请稍后重试')
      }
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setRetrying(null)
    }
  }

  const columns = [
    {
      key: 'applyNo',
      title: '申报单号',
      width: 126,
      render: (r) => <span className="font-mono text-xs text-ink-2">{r.applyNo}</span>,
    },
    {
      key: 'title',
      title: '标题',
      width: 100,
      ellipsis: true,
      render: (r) => <span className="truncate text-ink-1" title={r.title}>{r.title}</span>,
    },
    {
      key: 'typeName',
      title: '审批类型',
      width: 96,
      render: (r) => <CircleLabel icon="clipboardBlue">{r.typeName}</CircleLabel>,
    },
    {
      key: 'postAction',
      title: '终审动作',
      width: 122,
      render: (r) => <CircleLabel icon={r.postAction === 'UPDATE_PROJECT_BUDGET' ? 'flag' : 'folder'}>{r.actionLabel}</CircleLabel>,
    },
    {
      key: 'status',
      title: '任务状态',
      width: 112,
      render: (r) => (
        <CircleLabel icon={STATUS_ICON[r.status] || 'info'}>
          {r.statusLabel}
        </CircleLabel>
      ),
    },
    {
      key: 'retryCount',
      title: '重试次数',
      width: 72,
      align: 'right',
      render: (r) => <span className="tabular-nums text-ink-2">{r.retryCount}</span>,
    },
    {
      key: 'lastError',
      title: '最后错误',
      width: 100,
      ellipsis: true,
      render: (r) =>
        r.lastError ? (
          <span className="flex min-w-0 items-start gap-1 text-xs text-red-600" title={r.lastError}>
            <AlertTriangle size={12} className="mt-0.5 shrink-0" />
            <span className="min-w-0 flex-1 truncate">{r.lastError}</span>
          </span>
        ) : (
          <span className="text-xs text-ink-4">—</span>
        ),
    },
    {
      key: 'nextTime',
      title: '下次重试时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{r.nextTime ? fmtDateTime(r.nextTime) : '—'}</span>,
    },
    {
      key: 'projectName',
      title: '项目',
      width: 150,
      render: (r) => {
        if (!r.projectName) return <span className="text-xs text-ink-4">—</span>
        return (
          <span className="block truncate text-xs text-ink-2" title={r.projectName}>
            {r.projectName}
          </span>
        )
      },
    },
    {
      key: 'createdTime',
      title: '创建时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{fmtDateTime(r.createdTime)}</span>,
    },
    {
      key: 'finishedTime',
      title: '完成时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{r.finishedTime ? fmtDateTime(r.finishedTime) : '—'}</span>,
    },
    {
      key: 'op',
      title: '操作',
      width: 118,
      align: 'right',
      sticky: 'right',
      render: (r) => {
        if (Number(r.status) === 2) {
          return (
            <Button
              size="sm"
              variant="text"
              icon={RotateCw}
              loading={retrying === r.id}
              onClick={(e) => {
                e.stopPropagation()
                setConfirmRow(r)
              }}
            >
              重试落地
            </Button>
          )
        }
        if (Number(r.status) === 0) {
          return <span className="text-xs text-ink-4">自动重试中</span>
        }
        return null
      },
    },
  ]

  return (
    <Page>
      <PageHeader
        title="落地任务"
        description="项目服务接收落地任务后在这里执行立项或预算累加。执行失败会自动重试，耗尽或遇到不可重试错误时转人工处理。"
        extra={
          <Button icon={RefreshCw} onClick={() => load()}>
            刷新
          </Button>
        }
      />

      <Toolbar className="mt-3">
        <Select
          value={status}
          onChange={(v) => {
            setStatus(v)
            setPage(1)
          }}
          options={STATUS_OPTIONS}
          placeholder="全部状态"
          className="w-[150px]"
        />
        <Select
          value={postAction}
          onChange={(v) => {
            setPostAction(v)
            setPage(1)
          }}
          options={ACTION_OPTIONS}
          placeholder="全部终审动作"
          className="w-[160px]"
        />
        <SearchInput
          value={keyword}
          onChange={setKeyword}
          onClear={() => {
            setKeyword('')
            setPage(1)
            load({ keyword: '', pageNum: 1 })
          }}
          onKeyDown={(e) => e.key === 'Enter' && (setPage(1), load({ pageNum: 1 }))}
          placeholder="搜索标题、申报单号"
          className="w-[260px]"
        />
        <Button
          variant="primary"
          onClick={() => {
            setPage(1)
            load({ pageNum: 1 })
          }}
        >
          查询
        </Button>
        <Button
          onClick={() => {
            setStatus(null)
            setPostAction(null)
            setKeyword('')
            setPage(1)
            load({ status: null, postAction: null, keyword: '', pageNum: 1 })
          }}
        >
          重置
        </Button>
        <span className="ml-auto text-xs text-ink-4">
          共 <span className="tabular-nums text-ink-2">{total}</span> 条落地任务
        </span>
      </Toolbar>

      <div className="pm-card mt-3 overflow-hidden">
        <DataTable
          columns={columns}
          data={rows}
          loading={loading}
          rowKey="id"
          fixed
          minWidth={1398}
          emptyText="没有符合条件的落地任务"
          footer={
            <div className="px-3">
              <Pagination
                total={total}
                page={page}
                pageSize={pageSize}
                onChange={(p) => {
                  setPage(p)
                  load({ pageNum: p })
                }}
                onPageSizeChange={(s) => {
                  setPageSize(s)
                  setPage(1)
                  load({ pageSize: s, pageNum: 1 })
                }}
              />
            </div>
          }
        />
      </div>

      <ConfirmModal
        open={!!confirmRow}
        onClose={() => setConfirmRow(null)}
        onConfirm={() => retry(confirmRow)}
        title="重试落地"
        content={`确认重新执行「${confirmRow?.applyNo || ''}」的落地任务？将重置状态并重新排队执行。`}
        confirmText="确认重试"
      />
    </Page>
  )
}