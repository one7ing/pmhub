import { useEffect, useMemo, useRef, useState } from 'react'
import { AlertTriangle, Loader2 } from 'lucide-react'
import { Button, DataTable, Empty, Input, Pagination, Select } from '@/ui'
import { alertHistoryApi } from '@/api/monitorAlert'
import {
  HANDLE_OPTIONS,
  LEVEL_OPTIONS,
  RANGE_OPTIONS,
  SERVICE_OPTIONS,
  canHandle,
  channelName,
  fmtDateTime,
  fmtDuration,
  handleMeta,
  levelMeta,
  notifyMeta,
} from './alertUtils'

const PAGE_SIZE = 20
const DEFAULT_FILTERS = {
  range: '7d',
  startDate: '',
  endDate: '',
  level: null,
  serviceName: null,
  handleStatus: null,
}

const NOTIFY_SHORT = { EMAIL: '邮件', WECOM: '企业微信' }

/** 历史告警：筛选、分页表格与行内处理入口 */
export default function AlertHistory({ reloadToken = 0, onOpenDetail, onQuickHandle, handlingId, onLoadingChange }) {
  const [filters, setFilters] = useState(DEFAULT_FILTERS)
  const [page, setPage] = useState(1)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [failed, setFailed] = useState(false)
  const [nonce, setNonce] = useState(0)
  const loadingCallbackRef = useRef(onLoadingChange)
  loadingCallbackRef.current = onLoadingChange

  const validationError = useMemo(() => {
    if (filters.range !== 'custom') return ''
    if (!filters.startDate || !filters.endDate) return '请选择完整的开始和结束日期'
    if (filters.startDate > filters.endDate) return '开始日期不能晚于结束日期'
    return ''
  }, [filters.range, filters.startDate, filters.endDate])

  useEffect(() => {
    if (validationError) {
      setLoading(false)
      loadingCallbackRef.current?.(false)
      return undefined
    }
    let cancelled = false
    setLoading(true)
    setFailed(false)
    loadingCallbackRef.current?.(true)

    const params = { pageNum: page, pageSize: PAGE_SIZE }
    if (filters.range === 'custom') {
      params.startTime = filters.startDate
      params.endTime = filters.endDate
    } else {
      params.range = filters.range
    }
    if (filters.level) params.level = filters.level
    if (filters.serviceName) params.serviceName = filters.serviceName
    if (filters.handleStatus) params.handleStatus = filters.handleStatus

    alertHistoryApi(params, { silent: true })
      .then((data) => {
        if (cancelled) return
        const list = Array.isArray(data?.list) ? data.list : []
        const nextTotal = Number(data?.total) || 0
        // 处理/筛选后当前页可能为空，回退到有数据的页码边界
        if (list.length === 0 && page > 1 && nextTotal > 0) {
          setPage((prev) => Math.max(1, prev - 1))
          return
        }
        setRows(list)
        setTotal(nextTotal)
      })
      .catch(() => {
        if (!cancelled) setFailed(true)
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
          loadingCallbackRef.current?.(false)
        }
      })

    return () => {
      cancelled = true
    }
  }, [filters, page, reloadToken, nonce, validationError])

  const updateFilter = (patch) => {
    setFilters((prev) => ({ ...prev, ...patch }))
    setPage(1)
  }

  const resetFilters = () => {
    setFilters(DEFAULT_FILTERS)
    setPage(1)
    setNonce((value) => value + 1)
  }

  const retry = () => setNonce((value) => value + 1)

  const columns = [
    {
      key: 'level',
      title: '级别',
      width: 64,
      render: (row) => {
        const meta = levelMeta(row.level)
        return (
          <span className="inline-flex items-center gap-1.5 text-[13px] font-medium">
            <i className={`h-2 w-2 rounded-full ${meta.dot}`} />
            <span className={meta.text}>{meta.label}</span>
          </span>
        )
      },
    },
    {
      key: 'triggeredAt',
      title: '触发时间',
      width: 156,
      render: (row) => <span className="whitespace-nowrap font-num text-xs text-ink-2">{fmtDateTime(row.triggeredAt)}</span>,
    },
    {
      key: 'service',
      title: '服务',
      width: 80,
      render: (row) => (
        <span className="block max-w-[92px] truncate text-[13px] text-ink-1" title={row.serviceName || row.serviceLabel}>
          {row.serviceLabel || row.serviceName || '—'}
        </span>
      ),
    },
    {
      key: 'targetName',
      title: '告警对象',
      width: 104,
      render: (row) => (
        <span className="block max-w-[80px] truncate text-[13px] text-ink-1" title={row.targetName}>
          {row.targetName || '—'}
        </span>
      ),
    },
    {
      key: 'metricName',
      title: '告警项',
      width: 182,
      render: (row) => (
        <span className="block max-w-[160px] truncate text-[13px] text-ink-2" title={row.message || row.metricName}>
          {row.metricName || '—'}
        </span>
      ),
    },
    {
      key: 'value',
      title: '触发值 / 阈值',
      width: 160,
      render: (row) => (
        <div className="max-w-[136px] leading-[18px]">
          <div className="truncate text-[13px] font-medium text-ink-0" title={row.currentValue}>
            {row.currentValue || '—'}
          </div>
          <div className="truncate text-xs text-ink-3" title={row.thresholdValue}>
            阈值 {row.thresholdValue || '—'}
          </div>
        </div>
      ),
    },
    {
      key: 'durationSeconds',
      title: '持续时长',
      width: 84,
      render: (row) => <span className="whitespace-nowrap font-num text-[13px] text-ink-2">{fmtDuration(row.durationSeconds)}</span>,
    },
    {
      key: 'handleStatus',
      title: '处理状态',
      width: 104,
      render: (row) => {
        const meta = handleMeta(row.handleStatus)
        const handler = row.handlerName
        return (
          <span className="inline-flex max-w-[128px] items-center gap-1.5 text-[13px]">
            <i className={`h-1.5 w-1.5 shrink-0 rounded-full ${meta.dot}`} />
            <span className={`shrink-0 ${meta.text}`}>{meta.label}</span>
            {handler && row.handleStatus === 'PROCESSING' && (
              <span className="truncate text-xs text-ink-3" title={handler}>· {handler}</span>
            )}
          </span>
        )
      },
    },
    {
      key: 'notifications',
      title: '通知',
      width: 108,
      render: (row) => {
        const notifications = Array.isArray(row.notifications) ? row.notifications : []
        if (!notifications.length) return <span className="text-ink-5">—</span>
        return (
          <div className="flex flex-col gap-0.5 leading-[17px]">
            {notifications.map((item) => {
              const meta = notifyMeta(item.status)
              const short = NOTIFY_SHORT[item.channelCode] || channelName(item.channelCode, item.channelName)
              return (
                <span
                  key={item.channelCode}
                  className="inline-flex items-center gap-1 whitespace-nowrap text-xs"
                  title={`${item.channelName || short}：${meta.label}${item.message ? `，${item.message}` : ''}`}
                >
                  <i className={`h-1.5 w-1.5 shrink-0 rounded-full ${meta.dot}`} />
                  <span className="text-ink-3">{short}</span>
                  <span className={meta.text}>{meta.label}</span>
                </span>
              )
            })}
          </div>
        )
      },
    },
    {
      key: 'actions',
      title: '操作',
      width: 62,
      align: 'right',
      sticky: 'right',
      render: (row) => {
        const handleable = canHandle(row)
        const busy = handlingId === row.id
        return (
          <div onClick={(event) => event.stopPropagation()} className="flex justify-end">
            {handleable ? (
              <button
                type="button"
                disabled={busy || handlingId !== null}
                onClick={() => onQuickHandle?.(row.id)}
                className="inline-flex items-center gap-1 rounded-[4px] px-1.5 py-0.5 text-xs font-medium text-brand-600 transition-colors hover:bg-brand-50 hover:text-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {busy && <Loader2 size={12} className="animate-spin" />}
                {busy ? '处理中' : '处理'}
              </button>
            ) : (
              <button
                type="button"
                onClick={() => onOpenDetail?.(row.id)}
                className="rounded-[4px] px-1.5 py-0.5 text-xs font-medium text-brand-600 transition-colors hover:bg-brand-50 hover:text-brand-700"
              >
                查看
              </button>
            )}
          </div>
        )
      },
    },
  ]

  const tableEmpty = failed ? (
    <Empty
      compact
      icon={AlertTriangle}
      text="历史告警加载失败"
      description="请检查监控服务后重试"
      action={
        <Button variant="default" size="sm" onClick={retry}>
          重试
        </Button>
      }
    />
  ) : (
    <Empty text="暂无符合条件的告警" description="可以调整时间范围或筛选条件后重试" compact />
  )

  return (
    <div className="flex min-w-0 flex-col gap-3.5">
      <div className="pm-card flex flex-wrap items-center gap-2.5 px-4 py-2.5">
        <Select
          clearable={false}
          className="w-[128px]"
          value={filters.range}
          onChange={(value) => updateFilter({ range: value || '7d' })}
          options={RANGE_OPTIONS}
        />
        {filters.range === 'custom' && (
          <div className="flex flex-wrap items-center gap-1.5">
            <Input
              type="date"
              className="w-[142px]"
              value={filters.startDate}
              max={filters.endDate || undefined}
              onChange={(event) => updateFilter({ startDate: event.target.value })}
              aria-label="开始日期"
            />
            <span className="text-xs text-ink-3">至</span>
            <Input
              type="date"
              className="w-[142px]"
              value={filters.endDate}
              min={filters.startDate || undefined}
              onChange={(event) => updateFilter({ endDate: event.target.value })}
              aria-label="结束日期"
            />
          </div>
        )}
        <Select
          className="w-[118px]"
          value={filters.level}
          onChange={(value) => updateFilter({ level: value || null })}
          options={LEVEL_OPTIONS}
          placeholder="全部级别"
        />
        <Select
          className="w-[132px]"
          value={filters.serviceName}
          onChange={(value) => updateFilter({ serviceName: value || null })}
          options={SERVICE_OPTIONS}
          placeholder="全部服务"
        />
        <Select
          className="w-[128px]"
          value={filters.handleStatus}
          onChange={(value) => updateFilter({ handleStatus: value || null })}
          options={HANDLE_OPTIONS}
          placeholder="全部状态"
        />
        <button
          type="button"
          onClick={resetFilters}
          className="inline-flex h-8 items-center rounded-[5px] border border-line-1 bg-surface-card px-3 text-[13px] text-ink-2 transition-colors hover:border-brand-300 hover:text-brand-600"
        >
          重置
        </button>
        {validationError && (
          <span className="ml-auto text-xs text-warning-fg">{validationError}</span>
        )}
      </div>

      {failed && rows.length > 0 && (
        <button
          type="button"
          onClick={retry}
          className="flex items-center gap-2 rounded-[6px] border border-warning-border bg-warning-bg px-3 py-2 text-left text-xs text-warning-fg"
        >
          <AlertTriangle size={14} className="shrink-0" />
          本次刷新失败，当前展示上次成功数据，点击重试
        </button>
      )}

      <div className="pm-card min-w-0 overflow-hidden">
        <DataTable
          columns={columns}
          data={rows}
          loading={loading}
          rowKey="id"
          minWidth={1104}
          onRowClick={(row) => onOpenDetail?.(row.id)}
          empty={tableEmpty}
          className="min-w-0"
        />
        {total > 0 && (
          <div className="border-t border-line-2 px-4">
            <Pagination
              total={total}
              page={page}
              pageSize={PAGE_SIZE}
              onChange={(nextPage) => setPage(nextPage)}
              className="py-2.5"
            />
          </div>
        )}
      </div>
    </div>
  )
}