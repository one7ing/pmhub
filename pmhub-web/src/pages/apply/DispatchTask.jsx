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
import { pageDispatchApi, resendDispatchApi } from '@/api/landing'
import { fmtDateTime } from '@/lib/format'

const STATUS_ICON = {
  0: 'clockAmber',
  1: 'check',
  2: 'cross',
}

const STATUS_OPTIONS = [
  { label: '待投递', value: 0 },
  { label: '已接收', value: 1 },
  { label: '投递失败待人工', value: 2 },
]

export default function DispatchTask() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [status, setStatus] = useState(null)
  const [keyword, setKeyword] = useState('')
  const [resending, setResending] = useState(null)
  const [confirmRow, setConfirmRow] = useState(null)

  const load = (override = {}) => {
    setLoading(true)
    const queryStatus = 'status' in override ? override.status : status
    const queryKeyword = 'keyword' in override ? override.keyword : keyword
    pageDispatchApi({
      pageNum: override.pageNum ?? page,
      pageSize: override.pageSize ?? pageSize,
      status: queryStatus,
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
  }, [status])

  const resend = async (row) => {
    if (!row || Number(row.status) !== 2) return
    setResending(row.id)
    try {
      const okRes = await resendDispatchApi(row.id)
      if (okRes) {
        toast.success('已重新投递，稍后刷新查看结果')
      } else {
        toast.error('重新投递失败，请稍后重试')
      }
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setResending(null)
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
      width: 150,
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
      title: '投递状态',
      width: 134,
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
      width: 150,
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
      title: '下次投递时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{r.nextTime ? fmtDateTime(r.nextTime) : '—'}</span>,
    },
    {
      key: 'createdTime',
      title: '创建时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{fmtDateTime(r.createdTime)}</span>,
    },
    {
      key: 'deliveredTime',
      title: '已接收时间',
      width: 134,
      render: (r) => <span className="text-xs text-ink-3">{r.deliveredTime ? fmtDateTime(r.deliveredTime) : '—'}</span>,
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
              loading={resending === r.id}
              onClick={(e) => {
                e.stopPropagation()
                setConfirmRow(r)
              }}
            >
              重新投递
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
        title="投递任务"
        description="审批通过后需要落地的申报单会先生成投递记录，由申报服务负责送到项目服务。投递失败会自动重试，耗尽后转人工重新投递。"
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
            setKeyword('')
            setPage(1)
            load({ status: null, keyword: '', pageNum: 1 })
          }}
        >
          重置
        </Button>
        <span className="ml-auto text-xs text-ink-4">
          共 <span className="tabular-nums text-ink-2">{total}</span> 条投递记录
        </span>
      </Toolbar>

      <div className="pm-card mt-3 overflow-hidden">
        <DataTable
          columns={columns}
          data={rows}
          loading={loading}
          rowKey="id"
          fixed
          minWidth={1370}
          emptyText="没有符合条件的投递记录"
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
        onConfirm={() => resend(confirmRow)}
        title="重新投递"
        content={`确认重新投递「${confirmRow?.applyNo || ''}」？将重置投递状态并再次送到项目服务。`}
        confirmText="确认重新投递"
      />
    </Page>
  )
}