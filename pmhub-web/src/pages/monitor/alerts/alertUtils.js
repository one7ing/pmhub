/** 告警看板展示文案、时间格式化与状态行计算 */

export const LEVEL_META = {
  URGENT: { label: '紧急', dot: 'bg-danger', text: 'text-danger-fg', color: 'var(--danger)' },
  ATTENTION: { label: '关注', dot: 'bg-warning', text: 'text-warning-fg', color: 'var(--warning)' },
}

export const HANDLE_STATUS_META = {
  UNACKNOWLEDGED: { label: '未确认', dot: 'bg-ink-4', text: 'text-ink-2' },
  PROCESSING: { label: '处理中', dot: 'bg-brand-500', text: 'text-brand-600' },
  RECOVERED: { label: '已恢复', dot: 'bg-success', text: 'text-success-fg' },
}

export const ALERT_STATUS_META = {
  ACTIVE: { label: '活动', dot: 'bg-warning', text: 'text-warning-fg' },
  RECOVERED: { label: '已恢复', dot: 'bg-success', text: 'text-success-fg' },
}

export const NOTIFY_STATUS_META = {
  SENT: { label: '已发送', dot: 'bg-success', text: 'text-success-fg' },
  FAILED: { label: '发送失败', dot: 'bg-danger', text: 'text-danger-fg' },
  SKIPPED: { label: '未发送', dot: 'bg-ink-4', text: 'text-ink-3' },
}

export const CHANNEL_NAMES = {
  EMAIL: '邮件通知',
  WECOM: '企业微信通知',
}

export const SERVICE_OPTIONS = [
  { label: '系统管理', value: 'pmhub-system' },
  { label: '网关', value: 'pmhub-gateway' },
  { label: '认证服务', value: 'pmhub-auth' },
  { label: '项目管理', value: 'pmhub-project' },
  { label: '审批流程', value: 'pmhub-workflow' },
  { label: '监控服务', value: 'pmhub-monitor' },
]

export const RANGE_OPTIONS = [
  { label: '近 24 小时', value: '24h' },
  { label: '近 7 天', value: '7d' },
  { label: '近 30 天', value: '30d' },
  { label: '自定义', value: 'custom' },
]

export const LEVEL_OPTIONS = [
  { label: '紧急', value: 'URGENT' },
  { label: '关注', value: 'ATTENTION' },
]

export const HANDLE_OPTIONS = [
  { label: '未确认', value: 'UNACKNOWLEDGED' },
  { label: '处理中', value: 'PROCESSING' },
  { label: '已恢复', value: 'RECOVERED' },
]

export const levelMeta = (level) => LEVEL_META[level] || { label: level || '未知', dot: 'bg-ink-4', text: 'text-ink-3', color: 'var(--ink-4)' }

export const handleMeta = (status) => HANDLE_STATUS_META[status] || { label: status || '未知', dot: 'bg-ink-4', text: 'text-ink-3' }

export const notifyMeta = (status) => NOTIFY_STATUS_META[status] || { label: status || '未知', dot: 'bg-ink-4', text: 'text-ink-3' }

export const channelName = (code, fallback) => fallback || CHANNEL_NAMES[code] || code || '通知通道'

const pad2 = (n) => String(n).padStart(2, '0')

/** 格式化 Date 为 YYYY-MM-DD HH:mm:ss（浏览器本地时区） */
export function formatLocalDate(value) {
  if (!(value instanceof Date) || Number.isNaN(value.getTime())) return ''
  return `${value.getFullYear()}-${pad2(value.getMonth() + 1)}-${pad2(value.getDate())} ${pad2(value.getHours())}:${pad2(value.getMinutes())}:${pad2(value.getSeconds())}`
}

/** 后端时间字符串统一展示为 YYYY-MM-DD HH:mm:ss */
export function fmtDateTime(value) {
  if (!value) return '—'
  if (value instanceof Date) return formatLocalDate(value) || '—'
  const text = String(value).trim()
  if (!text) return '—'
  const matched = text.match(/^(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})(:\d{2})?/)
  if (matched) return `${matched[1]} ${matched[2]}${matched[3] || ':00'}`
  const parsed = new Date(text)
  return formatLocalDate(parsed) || text
}

/** 取 HH:mm:ss，用于“更新于” */
export function fmtClock(value) {
  const formatted = fmtDateTime(value)
  if (formatted === '—') return '—'
  return formatted.slice(11, 19)
}

/** 把后端时间字符串解析为毫秒时间戳 */
export function parseTime(value) {
  if (!value) return NaN
  if (value instanceof Date) return value.getTime()
  const text = String(value).trim()
  if (!text) return NaN
  const normalized = text.includes('T') ? text : text.replace(' ', 'T')
  const time = new Date(normalized).getTime()
  if (Number.isFinite(time)) return time
  return new Date(text).getTime()
}

/** 持续时长：不足 1 分钟按秒，超过 1 小时展示小时+分钟 */
export function fmtDuration(seconds) {
  const n = Number(seconds)
  if (!Number.isFinite(n) || n < 0) return '—'
  if (n < 60) return `${Math.floor(n)} 秒`
  if (n < 3600) return `${Math.floor(n / 60)} 分钟`
  const hours = Math.floor(n / 3600)
  const minutes = Math.floor((n % 3600) / 60)
  return minutes > 0 ? `${hours} 小时 ${minutes} 分钟` : `${hours} 小时`
}

/** 数字展示：整数不带小数，小数最多保留 1 位 */
export function fmtNumber(value, digits = 1) {
  const n = Number(value)
  if (!Number.isFinite(n)) return '—'
  if (Math.abs(n - Math.round(n)) < 0.0001) return String(Math.round(n))
  return n.toFixed(digits).replace(/\.?0+$/, '')
}

/** 根据 overview.meta 计算顶部通知通道状态行 */
export function resolveChannelStatus(meta) {
  if (!meta) return { dot: 'bg-ink-4', text: 'text-ink-3', message: '加载中…' }
  if (!meta.alertEnabled) {
    return { dot: 'bg-ink-4', text: 'text-ink-3', message: '告警评估已关闭' }
  }
  const channels = Array.isArray(meta.channels) ? meta.channels : []
  const enabled = channels.filter((item) => item?.enabled)
  const ready = enabled.filter((item) => item?.configured)
  const failed = ready.filter((item) => item?.lastStatus === 'FAILED')
  const unconfigured = enabled.filter((item) => !item?.configured)

  if (ready.length === 0) {
    const missing = unconfigured.map((item) => channelName(item.code, item.name)).join('、')
    return {
      dot: 'bg-warning',
      text: 'text-warning-fg',
      message: unconfigured.length ? `未配置通知通道 · ${missing} 待配置` : '未配置通知通道',
    }
  }
  if (failed.length > 0) {
    const names = failed.map((item) => channelName(item.code, item.name)).join('、')
    const prefix = failed.length === ready.length ? '通知通道异常' : '通知通道部分异常'
    return {
      dot: 'bg-danger',
      text: 'text-danger-fg',
      message: `${prefix} · ${names} 最近发送失败`,
    }
  }
  if (unconfigured.length > 0) {
    const names = unconfigured.map((item) => channelName(item.code, item.name)).join('、')
    return {
      dot: 'bg-warning',
      text: 'text-warning-fg',
      message: `通知通道未就绪 · ${names} 待配置`,
    }
  }
  return {
    dot: 'bg-success',
    text: 'text-success-fg',
    message: '通知通道正常',
  }
}

/** 是否可点击处理：仅活动且未确认；时间线条目只包含活动告警，缺省 status 时按活动处理 */
export const canHandle = (row) =>
  Boolean(row && (row.status === undefined || row.status === null || row.status === 'ACTIVE') && row.handleStatus === 'UNACKNOWLEDGED')