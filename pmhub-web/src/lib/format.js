import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

export const fmtDate = (v, pattern = 'YYYY-MM-DD') => (v ? dayjs(v).format(pattern) : '—')

/** 后端日期字段统一按 yyyy-MM-dd HH:mm:ss 解析，日期选择器只给到天时补零点 */
export const toDateTime = (v) => {
  if (!v) return null
  const s = String(v)
  return /^\d{4}-\d{2}-\d{2}$/.test(s) ? `${s} 00:00:00` : s
}

export const fmtDateTime = (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm') : '—')

export const fmtShort = (v) => {
  if (!v) return '—'
  const d = dayjs(v)
  if (!d.isValid()) return '—'
  return d.isSame(dayjs(), 'year') ? d.format('MM-DD') : d.format('YYYY-MM-DD')
}

export const fromNow = (v) => (v && dayjs(v).isValid() ? dayjs(v).fromNow() : '—')

export const isOverdue = (v) => (v ? dayjs(v).endOf('day').isBefore(dayjs()) : false)

export const daysLeft = (v) => (v ? dayjs(v).startOf('day').diff(dayjs().startOf('day'), 'day') : null)

export const fileSize = (bytes) => {
  const n = Number(bytes)
  if (!n || Number.isNaN(n)) return '—'
  const units = ['B', 'KB', 'MB', 'GB']
  let i = 0
  let v = n
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024
    i++
  }
  return `${v.toFixed(i === 0 ? 0 : 1)} ${units[i]}`
}

export const percent = (v) => `${Number(v || 0).toFixed(0)}%`

/** 金额：¥1,234.50；空值返回 — */
export const fmtMoney = (v) => {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  if (Number.isNaN(n)) return '—'
  return `¥${n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

/** 百分比：56.7%（入参为 0~100 的数值）；空值返回 — */
export const fmtPercent = (v, digits = 1) => {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  if (Number.isNaN(n)) return '—'
  return `${n.toFixed(digits)}%`
}

export const initials = (name = '') =>
  /[\u4e00-\u9fa5]/.test(name) ? name.slice(-2) : name.slice(0, 1).toUpperCase()
