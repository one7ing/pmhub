import { useEffect, useState } from 'react'
import { RefreshCw, RotateCw, AlertTriangle, Eye } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  IconButton,
  DataTable,
  CircleLabel,
  Select,
  Pagination,
  Drawer,
  toast,
} from '@/ui'
import { outboxPageApi, outboxResendApi } from '@/api/apply'
import { fmtDateTime } from '@/lib/format'

const STATUS = {
  0: { label: '待发送', icon: 'clockAmber' },
  1: { label: '已发送', icon: 'check' },
  2: { label: '失败待处理', icon: 'cross' },
  3: { label: '已跳过', icon: 'minus' },
}

const CHANNEL = {
  EMAIL: { label: '邮件', icon: 'mail' },
  WECOM: { label: '企业微信', icon: 'chat' },
  // 历史记录可能保留 LOG 渠道，仅用于展示，不在筛选入口提供
  LOG: { label: '调试日志', icon: 'log' },
}

/** 通知业务类型：按语义合并为审批提醒 / 审批结果 / 材料 / 时限四组图标 */
const BIZ = {
  APPLY_TODO: { label: '待办提醒', icon: 'bell' },
  APPLY_REJECT: { label: '驳回通知', icon: 'cross' },
  APPLY_PASS: { label: '通过通知', icon: 'check' },
  MATERIAL_MID: { label: '中期材料', icon: 'doc' },
  MATERIAL_FINISH: { label: '结项材料', icon: 'doc' },
  TASK_NEAR: { label: '任务临期', icon: 'clockAmber' },
  TASK_OVERDUE: { label: '任务逾期', icon: 'warnDanger' },
}

const STATUS_OPTIONS = [
  { label: '待发送', value: 0 },
  { label: '已发送', value: 1 },
  { label: '失败待处理', value: 2 },
  { label: '已跳过', value: 3 },
]

const CHANNEL_OPTIONS = [
  { label: '邮件', value: 'EMAIL' },
  { label: '企业微信', value: 'WECOM' },
]

export default function Outbox() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [status, setStatus] = useState(null)
  const [channel, setChannel] = useState(null)
  const [detail, setDetail] = useState(null)
  const [resending, setResending] = useState(null)

  const load = (override = {}) => {
    setLoading(true)
    // 显式区分「本次覆盖为 null」和「沿用当前状态」，避免重置筛选时仍带上旧条件
    const queryStatus = 'status' in override ? override.status : status
    const queryChannel = 'channel' in override ? override.channel : channel
    outboxPageApi({
      pageNum: override.pageNum ?? page,
      pageSize: override.pageSize ?? pageSize,
      status: queryStatus,
      channel: queryChannel,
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
  }, [status, channel])

  const resend = async (row) => {
    // 只有失败待处理记录允许重发，后端也会再次校验
    if (!row || Number(row.status) !== 2) return
    setResending(row.id)
    try {
      await outboxResendApi(row.id)
      toast.success('已重新入队，等待任务发送')
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setResending(null)
    }
  }

  const columns = [
    {
      key: 'receiver',
      title: '收件人',
      width: 160,
      render: (r) => (
        <div className="min-w-0">
          <div className="truncate text-ink-1">{r.receiverName || '—'}</div>
          <div className="truncate text-2xs text-ink-4">{r.receiverAddr || '—'}</div>
        </div>
      ),
    },
    {
      key: 'title',
      title: '通知内容',
      width: 274,
      ellipsis: true,
      render: (r) => (
        <div className="flex min-w-0 items-center gap-2">
          <CircleLabel icon={BIZ[r.bizType]?.icon || 'info'}>
            {BIZ[r.bizType]?.label || r.bizType || '通知'}
          </CircleLabel>
          <span className="truncate text-ink-1" title={r.title}>
            {r.title}
          </span>
        </div>
      ),
    },
    {
      key: 'channel',
      title: '渠道',
      width: 102,
      render: (r) => {
        const C = CHANNEL[r.channel] || {}
        return <CircleLabel icon={C.icon || 'mail'}>{C.label || r.channel}</CircleLabel>
      },
    },
    {
      key: 'status',
      title: '状态',
      width: 106,
      render: (r) => (
        <CircleLabel icon={STATUS[r.status]?.icon || 'info'}>
          {STATUS[r.status]?.label || '—'}
        </CircleLabel>
      ),
    },
    {
      key: 'retryCount',
      title: '重试 / 下次',
      width: 134,
      render: (r) => (
        <div className="min-w-0">
          <div className="text-xs text-ink-2">重试 {r.retryCount ?? 0} 次</div>
          <div className="truncate text-2xs text-ink-4">
            {r.nextTime ? fmtDateTime(r.nextTime) : '—'}
          </div>
        </div>
      ),
    },
    {
      key: 'sentTime',
      title: '发送时间',
      width: 142,
      render: (r) => <span className="text-xs text-ink-3">{fmtDateTime(r.sentTime)}</span>,
    },
    {
      key: 'errorMsg',
      title: '失败原因',
      width: 140,
      ellipsis: true,
      render: (r) =>
        r.errorMsg ? (
          <span className="flex min-w-0 items-start gap-1 text-xs text-red-600" title={r.errorMsg}>
            <AlertTriangle size={12} className="mt-0.5 shrink-0" />
            <span className="min-w-0 flex-1 truncate">{r.errorMsg}</span>
          </span>
        ) : (
          <span className="text-xs text-ink-4">—</span>
        ),
    },
    {
      key: 'op',
      title: '操作',
      width: 130,
      align: 'right',
      render: (r) => (
        <div className="flex items-center justify-end gap-0.5" onClick={(e) => e.stopPropagation()}>
          <IconButton icon={Eye} size={26} tip="查看详情" onClick={() => setDetail(r)} />
          {Number(r.status) === 2 && (
            <Button
              size="sm"
              variant="text"
              icon={RotateCw}
              loading={resending === r.id}
              onClick={() => resend(r)}
            >
              重发
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <Page>
      <PageHeader
        title="通知发件箱"
        description="审批申报通知的发送记录与重试队列。发送失败会自动重试，重试耗尽后进入失败待处理，可人工重新入队。"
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
          className="w-[132px]"
        />
        <Select
          value={channel}
          onChange={(v) => {
            setChannel(v)
            setPage(1)
          }}
          options={CHANNEL_OPTIONS}
          placeholder="全部渠道"
          className="w-[132px]"
        />
        <Button
          onClick={() => {
            setStatus(null)
            setChannel(null)
            setPage(1)
            load({ status: null, channel: null, pageNum: 1 })
          }}
        >
          重置
        </Button>
        <span className="ml-auto text-xs text-ink-4">
          共 <span className="tabular-nums text-ink-2">{total}</span> 条发送记录
        </span>
      </Toolbar>

      <div className="pm-card mt-3 overflow-hidden">
        <DataTable
          columns={columns}
          data={rows}
          loading={loading}
          rowKey="id"
          fixed
          onRowClick={(row) => setDetail(row)}
          emptyText="没有符合条件的发送记录"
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

      <Drawer
        open={!!detail}
        onClose={() => setDetail(null)}
        title="发送记录详情"
        subtitle={detail ? `${CHANNEL[detail.channel]?.label || detail.channel} · ${detail.receiverName || ''}` : ''}
        width={560}
        footer={
          detail ? (
            <>
              <Button onClick={() => setDetail(null)}>关闭</Button>
              {Number(detail.status) === 2 && (
                <Button
                  variant="primary"
                  icon={RotateCw}
                  loading={resending === detail.id}
                  onClick={() => resend(detail)}
                >
                  重发
                </Button>
              )}
            </>
          ) : null
        }
      >
        {detail && (
          <div className="space-y-3 p-5">
            <div className="flex flex-wrap items-center gap-3">
              <CircleLabel icon={STATUS[detail.status]?.icon || 'info'}>
                {STATUS[detail.status]?.label}
              </CircleLabel>
              <CircleLabel icon={BIZ[detail.bizType]?.icon || 'info'}>
                {BIZ[detail.bizType]?.label || detail.bizType || '通知'}
              </CircleLabel>
              <CircleLabel icon={CHANNEL[detail.channel]?.icon || 'mail'}>
                {CHANNEL[detail.channel]?.label || detail.channel}
              </CircleLabel>
              <span className="text-2xs text-ink-4">第 {detail.round ?? 1} 轮 · 重试 {detail.retryCount ?? 0} 次</span>
            </div>

            <div>
              <div className="text-xs text-ink-4">标题</div>
              <div className="mt-1 text-sm text-ink-1">{detail.title}</div>
            </div>

            <div>
              <div className="text-xs text-ink-4">正文</div>
              <div className="mt-1 whitespace-pre-wrap rounded bg-surface-subtle p-3 text-sm leading-6 text-ink-2">
                {detail.content || '—'}
              </div>
            </div>

            {detail.errorMsg && (
              <div>
                <div className="text-xs text-ink-4">失败原因</div>
                <div className="mt-1 rounded border border-red-100 bg-red-50 p-3 text-xs leading-5 text-red-600">
                  {detail.errorMsg}
                </div>
              </div>
            )}

            <div className="overflow-hidden rounded-[4px] border border-line-3 text-xs">
              {[
                ['收件人', `${detail.receiverName || '—'}（${detail.receiverAddr || '—'}）`],
                ['下次尝试', fmtDateTime(detail.nextTime)],
                ['发送时间', fmtDateTime(detail.sentTime)],
                ['创建时间', fmtDateTime(detail.createdTime)],
                ['更新时间', fmtDateTime(detail.updatedTime)],
              ].map(([k, v]) => (
                <div key={k} className="flex border-b border-[#F0F1F4] last:border-b-0">
                  <span className="w-[88px] shrink-0 border-r border-[#F0F1F4] bg-surface-subtle px-3 py-2 text-[#646A73]">{k}</span>
                  <span className="min-w-0 flex-1 break-all px-3 py-2 text-[#333A45]">{v}</span>
                </div>
              ))}
            </div>
          </div>
        )}
      </Drawer>
    </Page>
  )
}