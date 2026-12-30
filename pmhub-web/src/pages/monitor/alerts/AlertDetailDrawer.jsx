import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertTriangle, ChevronRight, RefreshCw } from 'lucide-react'
import { Button, Drawer, Skeleton, toast } from '@/ui'
import { alertDetailApi, alertHandleApi } from '@/api/monitorAlert'
import {
  ALERT_STATUS_META,
  canHandle,
  channelName,
  fmtDateTime,
  fmtDuration,
  handleMeta,
  levelMeta,
  notifyMeta,
} from './alertUtils'

function InfoItem({ label, value, wide }) {
  return (
    <div className={wide ? 'col-span-2 min-w-0' : 'min-w-0'}>
      <dt className="text-xs leading-[18px] text-ink-3">{label}</dt>
      <dd className="mt-0.5 break-all text-[13px] leading-5 text-ink-1">{value || '—'}</dd>
    </div>
  )
}

/** 告警详情抽屉：基础信息、处理信息、通知记录与处理操作 */
export default function AlertDetailDrawer({ alertId, onClose, onChanged }) {
  const navigate = useNavigate()
  const open = alertId !== null && alertId !== undefined
  const [detail, setDetail] = useState(null)
  const [loading, setLoading] = useState(false)
  const [failed, setFailed] = useState(false)
  const [errorMsg, setErrorMsg] = useState('')
  const [handling, setHandling] = useState(false)
  const [actionError, setActionError] = useState('')
  const [reloadNonce, setReloadNonce] = useState(0)

  useEffect(() => {
    if (!open) return undefined
    let cancelled = false
    setDetail(null)
    setLoading(true)
    setFailed(false)
    setErrorMsg('')
    setActionError('')
    setHandling(false)
    alertDetailApi(alertId, { silent: true })
      .then((data) => {
        if (cancelled) return
        setDetail(data)
      })
      .catch((error) => {
        if (cancelled) return
        setFailed(true)
        setErrorMsg(error?.message || '告警详情加载失败')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [open, alertId, reloadNonce])

  const handleAlert = async () => {
    if (!detail || handling) return
    setHandling(true)
    setActionError('')
    try {
      const updated = await alertHandleApi(detail.id, { silent: true })
      setDetail(updated)
      toast.success('已开始处理')
      onChanged?.()
    } catch (error) {
      const message = error?.message || '处理失败，请稍后重试'
      setActionError(message)
      toast.error(message)
      onChanged?.()
      try {
        const latest = await alertDetailApi(detail.id, { silent: true })
        setDetail((prev) => (prev && prev.id === latest?.id ? latest : prev))
      } catch {
        // 刷新失败时保留当前详情与错误提示，用户可关闭后重试
      }
    } finally {
      setHandling(false)
    }
  }

  const goService = () => {
    if (!detail?.serviceName) return
    onClose?.()
    navigate(`/monitor/services/${encodeURIComponent(detail.serviceName)}`)
  }

  const statusMeta = detail ? ALERT_STATUS_META[detail.status] || { label: detail.status || '—', dot: 'bg-ink-4', text: 'text-ink-3' } : null
  const level = detail ? levelMeta(detail.level) : null
  const triggerLevel = detail ? levelMeta(detail.triggerLevel || detail.level) : null
  const handleable = canHandle(detail)
  const notifications = Array.isArray(detail?.notifications) ? detail.notifications : []

  let footer
  if (detail && (detail.serviceName || handleable)) {
    footer = (
      <>
        {detail.serviceName && (
          <Button variant="default" size="md" iconRight={ChevronRight} className="mr-auto" onClick={goService}>
            进入服务详情
          </Button>
        )}
        {handleable && (
          <Button variant="primary" size="md" loading={handling} disabled={handling} onClick={handleAlert}>
            {handling ? '处理中…' : '处理'}
          </Button>
        )}
      </>
    )
  }

  const title = (
    <span className="flex items-center gap-2">
      {statusMeta && <i className={`h-2 w-2 shrink-0 rounded-full ${level?.dot || 'bg-ink-4'}`} />}
      <span className="truncate">{detail?.metricName || '告警详情'}</span>
    </span>
  )
  const subtitle = detail
    ? `${detail.serviceLabel || detail.serviceName || '未知服务'} · ${detail.targetName || '—'}`
    : undefined

  return (
    <Drawer open={open} onClose={onClose} title={title} subtitle={subtitle} width={560} footer={footer}>
      {loading && !detail && (
        <div className="flex flex-col gap-4">
          <Skeleton className="h-[92px] w-full rounded-[6px]" />
          <div className="grid grid-cols-2 gap-3">
            {Array.from({ length: 6 }).map((_, index) => (
              <div key={index}>
                <Skeleton className="h-3 w-16" />
                <Skeleton className="mt-2 h-4 w-32" />
              </div>
            ))}
          </div>
          <Skeleton className="h-24 w-full rounded-[6px]" />
          <Skeleton className="h-20 w-full rounded-[6px]" />
        </div>
      )}

      {!loading && failed && !detail && (
        <div className="flex flex-col items-center justify-center gap-2 py-14 text-center">
          <AlertTriangle size={22} className="text-warning" />
          <p className="text-sm text-ink-2">告警详情加载失败</p>
          <p className="text-xs text-ink-3">{errorMsg || '请稍后重试'}</p>
          <Button
            variant="default"
            size="sm"
            icon={RefreshCw}
            className="mt-2"
            onClick={() => setReloadNonce((value) => value + 1)}
          >
            重新加载
          </Button>
        </div>
      )}

      {detail && (
        <div className="flex flex-col gap-5">
          {/* 当前状态与关键数值 */}
          <div className="rounded-[6px] border border-line-2 bg-surface-subtle px-4 py-3">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5 text-xs">
              <span className="inline-flex items-center gap-1.5">
                <i className={`h-2 w-2 rounded-full ${level?.dot}`} />
                <span className={`font-medium ${level?.text}`}>{level?.label}</span>
              </span>
              <span className="text-ink-5">|</span>
              <span className="inline-flex items-center gap-1.5">
                <i className={`h-1.5 w-1.5 rounded-full ${statusMeta?.dot}`} />
                <span className={statusMeta?.text}>{statusMeta?.label}</span>
              </span>
              {detail.handleStatus && detail.handleStatus !== 'RECOVERED' && (
                <>
                  <span className="text-ink-5">|</span>
                  <span className="inline-flex items-center gap-1.5">
                    <i className={`h-1.5 w-1.5 rounded-full ${handleMeta(detail.handleStatus).dot}`} />
                    <span className={handleMeta(detail.handleStatus).text}>{handleMeta(detail.handleStatus).label}</span>
                  </span>
                </>
              )}
              {detail.triggerLevel && detail.triggerLevel !== detail.level && (
                <span className="text-ink-3">
                  首次触发为{triggerLevel?.label}
                </span>
              )}
            </div>
            <div className="mt-3 flex flex-wrap items-end justify-between gap-3">
              <div className="min-w-0">
                <div className="text-xs text-ink-3">当前值</div>
                <div className="mt-0.5 break-all font-num text-[20px] font-bold leading-7 text-ink-0">
                  {detail.currentValue || '—'}
                </div>
              </div>
              <div className="shrink-0 text-right text-xs text-ink-3">
                <div>阈值</div>
                <div className="mt-0.5 font-num text-[14px] font-semibold text-ink-1">{detail.thresholdValue || '—'}</div>
              </div>
            </div>
          </div>

          {actionError && (
            <div className="flex items-start gap-2 rounded-[6px] border border-danger-border bg-danger-bg px-3 py-2 text-xs leading-5 text-danger-fg">
              <AlertTriangle size={14} className="mt-0.5 shrink-0" />
              <span>{actionError}</span>
            </div>
          )}

          <section>
            <h3 className="mb-2.5 text-[13px] font-semibold text-ink-0">基本信息</h3>
            <dl className="grid grid-cols-2 gap-x-4 gap-y-3">
              <InfoItem
                label="服务"
                value={`${detail.serviceLabel || detail.serviceName || '未知服务'}${
                  detail.serviceName ? `（${detail.serviceName}）` : ''
                }`}
                wide
              />
              <InfoItem label="告警对象" value={detail.targetName} wide />
              {detail.instanceKey && <InfoItem label="实例" value={detail.instanceKey} wide />}
              {detail.poolBeanName && (
                <InfoItem
                  label="线程池"
                  value={
                    detail.poolBusinessName && detail.poolBusinessName !== detail.poolBeanName
                      ? `${detail.poolBusinessName}（${detail.poolBeanName}）`
                      : detail.poolBeanName
                  }
                  wide
                />
              )}
              <InfoItem label="告警项" value={detail.metricName} />
              <InfoItem label="持续时长" value={fmtDuration(detail.durationSeconds)} />
              <InfoItem label="触发时间" value={fmtDateTime(detail.triggeredAt)} />
              <InfoItem label="最近命中" value={fmtDateTime(detail.lastSeenAt)} />
              <InfoItem label="恢复时间" value={detail.recoveredAt ? fmtDateTime(detail.recoveredAt) : '尚未恢复'} />
              <InfoItem label="当前状态" value={statusMeta?.label} />
            </dl>
          </section>

          {(detail.message || detail.advice) && (
            <section className="border-t border-line-3 pt-4">
              <h3 className="mb-2.5 text-[13px] font-semibold text-ink-0">告警说明与处理建议</h3>
              <div className="flex flex-col gap-2.5 text-[13px] leading-5">
                {detail.message && (
                  <div>
                    <div className="text-xs text-ink-3">告警说明</div>
                    <p className="mt-0.5 break-words text-ink-1">{detail.message}</p>
                  </div>
                )}
                {detail.advice && (
                  <div>
                    <div className="text-xs text-ink-3">处理建议</div>
                    <p className="mt-0.5 break-words text-ink-1">{detail.advice}</p>
                  </div>
                )}
              </div>
            </section>
          )}

          <section className="border-t border-line-3 pt-4">
            <h3 className="mb-2.5 text-[13px] font-semibold text-ink-0">处理信息</h3>
            <div className="rounded-[6px] border border-line-2 bg-surface-card px-3 py-2.5 text-[13px] leading-5 text-ink-2">
              {detail.handleStatus === 'PROCESSING' && (
                <dl className="grid grid-cols-2 gap-x-4 gap-y-2">
                  <InfoItem label="处理人" value={detail.handlerName || '—'} />
                  <InfoItem label="处理时间" value={fmtDateTime(detail.handledAt)} />
                </dl>
              )}
              {detail.handleStatus === 'RECOVERED' && (
                <div className="flex flex-col gap-1">
                  <p>告警已自动恢复{detail.recoveredAt ? ` · ${fmtDateTime(detail.recoveredAt)}` : ''}</p>
                  {detail.handlerName && (
                    <p className="text-xs text-ink-3">
                      曾由 {detail.handlerName} 认领
                      {detail.handledAt ? ` · ${fmtDateTime(detail.handledAt)}` : ''}
                    </p>
                  )}
                </div>
              )}
              {detail.handleStatus === 'UNACKNOWLEDGED' && (
                <p>尚未确认处理，点击下方“处理”认领该告警。</p>
              )}
            </div>
          </section>

          <section className="border-t border-line-3 pt-4">
            <div className="mb-2.5 flex items-center justify-between gap-2">
              <h3 className="text-[13px] font-semibold text-ink-0">通知记录</h3>
              <span className="text-xs text-ink-3">各通道最近一次发送状态</span>
            </div>
            {notifications.length === 0 ? (
              <div className="rounded-[6px] border border-line-2 bg-surface-card px-3 py-4 text-center text-xs text-ink-3">
                暂无通知记录
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                {notifications.map((item) => {
                  const meta = notifyMeta(item.status)
                  return (
                    <div key={item.channelCode} className="rounded-[6px] border border-line-2 bg-surface-card px-3 py-2.5">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          <span className="text-[13px] font-semibold text-ink-0">
                            {channelName(item.channelCode, item.channelName)}
                          </span>
                          <span className="inline-flex items-center gap-1 text-xs">
                            <i className={`h-1.5 w-1.5 rounded-full ${meta.dot}`} />
                            <span className={meta.text}>{meta.label}</span>
                          </span>
                        </div>
                        {item.targetSummary && <span className="text-xs text-ink-3">{item.targetSummary}</span>}
                      </div>
                      {item.message && (
                        <p className="mt-1 break-all text-xs leading-5 text-ink-2">{item.message}</p>
                      )}
                      <div className="mt-1.5 flex flex-wrap gap-x-4 gap-y-0.5 text-xs text-ink-3">
                        <span>最近尝试 {fmtDateTime(item.lastAttemptAt)}</span>
                        {item.sentAt && <span>最近成功 {fmtDateTime(item.sentAt)}</span>}
                        {Number(item.retryCount) > 0 && <span>重试 {item.retryCount} 次</span>}
                      </div>
                    </div>
                  )
                })}
              </div>
            )}
          </section>
        </div>
      )}
    </Drawer>
  )
}