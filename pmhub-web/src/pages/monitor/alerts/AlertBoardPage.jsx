import { useCallback, useEffect, useRef, useState } from 'react'
import { AlertTriangle, RefreshCw } from 'lucide-react'
import { Skeleton, Switch, Tabs, toast } from '@/ui'
import { alertHandleApi, alertOverviewApi } from '@/api/monitorAlert'
import { fmtClock, resolveChannelStatus } from './alertUtils'
import AlertOverview from './AlertOverview'
import AlertHistory from './AlertHistory'
import AlertDetailDrawer from './AlertDetailDrawer'

const AUTO_REFRESH_MS = 30000

function OverviewSkeleton() {
  return (
    <div className="flex flex-col gap-3.5">
      <div className="grid grid-cols-1 gap-3.5 xl:grid-cols-[minmax(0,2fr)_minmax(300px,1fr)]">
        <Skeleton className="h-[316px] rounded-[8px] border border-line-2" />
        <Skeleton className="h-[316px] rounded-[8px] border border-line-2" />
      </div>
      <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 xl:grid-cols-3">
        <Skeleton className="h-[318px] rounded-[8px] border border-line-2" />
        <Skeleton className="h-[318px] rounded-[8px] border border-line-2" />
        <Skeleton className="h-[318px] rounded-[8px] border border-line-2" />
      </div>
      <Skeleton className="h-[180px] rounded-[8px] border border-line-2" />
    </div>
  )
}

/** 告警看板：告警总览 / 历史告警双页签，总览 30 秒自动刷新 */
export default function AlertBoardPage() {
  const [tab, setTab] = useState('overview')
  const [auto, setAuto] = useState(true)
  const [overview, setOverview] = useState(null)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [failed, setFailed] = useState(false)
  const [pollReset, setPollReset] = useState(0)
  const [historyReloadToken, setHistoryReloadToken] = useState(0)
  const [historyLoading, setHistoryLoading] = useState(false)
  const [detailId, setDetailId] = useState(null)
  const [handlingId, setHandlingId] = useState(null)

  const mountedRef = useRef(true)
  const inFlightRef = useRef(false)
  const loadOverviewRef = useRef(null)

  const loadOverview = useCallback(async () => {
    if (inFlightRef.current) return
    inFlightRef.current = true
    setRefreshing(true)
    try {
      const data = await alertOverviewApi({ silent: true })
      if (!mountedRef.current) return
      setOverview(data || null)
      setFailed(false)
    } catch {
      if (mountedRef.current) setFailed(true)
    } finally {
      inFlightRef.current = false
      if (mountedRef.current) {
        setRefreshing(false)
        setLoading(false)
      }
    }
  }, [])

  loadOverviewRef.current = loadOverview

  useEffect(() => {
    mountedRef.current = true
    loadOverviewRef.current?.()
    return () => {
      mountedRef.current = false
    }
  }, [])

  // 自动刷新只作用于告警总览；页签隐藏或关闭开关时停止轮询
  useEffect(() => {
    if (!auto || tab !== 'overview') return undefined
    const tick = () => {
      if (document.visibilityState === 'hidden') return
      loadOverviewRef.current?.()
    }
    const timer = setInterval(tick, AUTO_REFRESH_MS)
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') loadOverviewRef.current?.()
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [auto, tab, pollReset])

  // 从历史页签切回总览时立即静默刷新一次，避免停留在旧数据
  const prevTabRef = useRef(tab)
  useEffect(() => {
    if (prevTabRef.current !== tab) {
      prevTabRef.current = tab
      if (tab === 'overview') loadOverviewRef.current?.()
    }
  }, [tab])

  const refreshAfterChange = useCallback(() => {
    loadOverviewRef.current?.()
    setHistoryReloadToken((value) => value + 1)
  }, [])

  const refreshCurrent = () => {
    if (tab === 'overview') {
      loadOverviewRef.current?.()
      setPollReset((value) => value + 1)
    } else {
      setHistoryReloadToken((value) => value + 1)
    }
  }

  const openDetail = useCallback((id) => setDetailId(id), [])
  const closeDetail = useCallback(() => setDetailId(null), [])

  const quickHandle = async (id) => {
    if (handlingId !== null || id === null || id === undefined) return
    setHandlingId(id)
    try {
      await alertHandleApi(id, { silent: true })
      toast.success('已开始处理')
    } catch (error) {
      toast.error(error?.message || '处理失败，请稍后重试')
    } finally {
      setHandlingId(null)
      refreshAfterChange()
      setDetailId(id)
    }
  }

  const activeTotal = overview?.active?.total
  const channelStatus = overview?.meta
    ? resolveChannelStatus(overview.meta)
    : failed
      ? { dot: 'bg-ink-4', text: 'text-ink-3', message: '告警服务暂不可用' }
      : { dot: 'bg-ink-4', text: 'text-ink-3', message: '加载中…' }
  const headerRefreshing = tab === 'overview' ? refreshing : historyLoading

  return (
    <div className="mx-auto w-full max-w-[1440px] px-5 py-4 pb-6">
      <div className="flex flex-col gap-3.5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
            <h1 className="text-[22px] font-bold leading-[30px] tracking-[0.3px] text-ink-1">告警看板</h1>
            <span className="text-xs text-ink-4">图形化态势 · 服务分布 · 活动时间线</span>
          </div>
          <div className="flex flex-wrap items-center gap-3.5 text-xs text-ink-3">
            <Switch checked={auto} onChange={setAuto} label="每 30 秒自动刷新" />
            <span className="font-mono text-ink-4">更新于 {fmtClock(overview?.generatedAt)}</span>
            <button
              type="button"
              onClick={refreshCurrent}
              disabled={headerRefreshing}
              className="inline-flex h-[30px] items-center gap-1.5 rounded-[6px] border border-line-1 bg-surface-card px-3 text-ink-2 transition-colors hover:border-brand-500 hover:text-brand-600 disabled:opacity-60"
            >
              <RefreshCw size={13} className={headerRefreshing ? 'animate-spin' : ''} />
              刷新
            </button>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 border-b border-line-2">
          <Tabs
            bordered={false}
            value={tab}
            onChange={setTab}
            items={[
              { key: 'overview', label: '告警总览', count: activeTotal },
              { key: 'history', label: '历史告警' },
            ]}
          />
          <div className={`flex h-8 items-center gap-1.5 text-xs ${channelStatus.text}`}>
            <i className={`h-1.5 w-1.5 shrink-0 rounded-full ${channelStatus.dot}`} />
            <span>{channelStatus.message}</span>
          </div>
        </div>

        {tab === 'overview' && (
          <>
            {failed && overview && (
              <button
                type="button"
                onClick={refreshCurrent}
                className="flex items-center gap-2 rounded-[6px] border border-warning-border bg-warning-bg px-3 py-2 text-left text-xs text-warning-fg"
              >
                <AlertTriangle size={14} className="shrink-0" />
                本次刷新失败，当前展示上次成功数据，点击重试
              </button>
            )}

            {loading && !overview && <OverviewSkeleton />}

            {!overview && !loading && failed && (
              <div className="pm-card flex h-[280px] flex-col items-center justify-center gap-3 text-sm text-ink-3">
                <AlertTriangle size={22} className="text-warning" />
                告警数据获取失败，请确认监控服务可访问后重试
                <button
                  type="button"
                  onClick={refreshCurrent}
                  disabled={headerRefreshing}
                  className="inline-flex h-8 items-center gap-1.5 rounded-[6px] border border-line-2 bg-surface-card px-3 text-xs text-ink-2 hover:border-brand-500 hover:text-brand-600 disabled:opacity-60"
                >
                  <RefreshCw size={13} className={headerRefreshing ? 'animate-spin' : ''} />
                  重新加载
                </button>
              </div>
            )}

            {overview && <AlertOverview data={overview} onOpenDetail={openDetail} />}
          </>
        )}

        {tab === 'history' && (
          <AlertHistory
            reloadToken={historyReloadToken}
            onOpenDetail={openDetail}
            onQuickHandle={quickHandle}
            handlingId={handlingId}
            onLoadingChange={setHistoryLoading}
          />
        )}
      </div>

      <AlertDetailDrawer alertId={detailId} onClose={closeDetail} onChanged={refreshAfterChange} />
    </div>
  )
}