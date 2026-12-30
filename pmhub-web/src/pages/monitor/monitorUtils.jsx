/**
 * 监控中心展示映射与格式化工具。
 * 状态口径与后端 DTO 对齐：实例 up/down/unknown/offline；服务 UP/DEGRADED/DOWN/UNREGISTERED；
 * 线程池 NORMAL/WARN/IDLE。
 */

/** 实例状态 → 标签配色（实例详情页保留使用） */
export const INSTANCE_STATUS = {
  up: { label: '在线', tone: 'success' },
  down: { label: '异常', tone: 'danger' },
  unknown: { label: '未知', tone: 'warning' },
  offline: { label: '离线', tone: 'default' },
}

/** 服务状态 → 标签文案与配色 */
export const SERVICE_STATUS = {
  UP: { label: '在线', tone: 'success' },
  DEGRADED: { label: '关注', tone: 'warning' },
  DOWN: { label: '异常', tone: 'danger' },
  UNREGISTERED: { label: '未注册', tone: 'default' },
}

/** 线程池状态 → 标签文案与配色 */
export const POOL_STATE = {
  NORMAL: { label: '正常', tone: 'success' },
  WARN: { label: '关注', tone: 'warning' },
  IDLE: { label: '空闲', tone: 'default' },
}

/** 服务名 → 中文名 */
export const SERVICE_NAME = {
  'pmhub-gateway': '网关',
  'pmhub-auth': '认证服务',
  'pmhub-system': '系统管理',
  'pmhub-project': '项目管理',
  'pmhub-workflow': '审批流程',
  'pmhub-monitor': '监控服务',
}

const pad2 = (n) => String(n).padStart(2, '0')

/** 时间戳 → HH:mm:ss */
export function fmtClock(ms) {
  if (!ms) return '—'
  const d = new Date(Number(ms))
  if (Number.isNaN(d.getTime())) return '—'
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`
}

/** 时间戳 → YYYY-MM-DD HH:mm */
export function fmtDateTime(ms) {
  if (!ms) return '未上报'
  const d = new Date(Number(ms))
  if (Number.isNaN(d.getTime())) return '未上报'
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** 运行秒数 → 已运行时长（紧凑版，用于服务列表）；null 返回 '未上报' */
export function fmtUptime(seconds) {
  if (seconds === null || seconds === undefined) return '未上报'
  const n = Number(seconds)
  if (Number.isNaN(n) || n < 0) return '未上报'
  const d = Math.floor(n / 86400)
  const h = Math.floor((n % 86400) / 3600)
  const m = Math.floor((n % 3600) / 60)
  if (d > 0) return `${d} 天 ${h} 时`
  if (h > 0) return `${h} 时 ${m} 分`
  return `${m} 分`
}

/** 运行秒数 → 已运行时长（完整版，用于服务详情标题）；null 返回 '未上报' */
export function fmtUptimeLong(seconds) {
  if (seconds === null || seconds === undefined) return '未上报'
  const n = Number(seconds)
  if (Number.isNaN(n) || n < 0) return '未上报'
  const d = Math.floor(n / 86400)
  const h = Math.floor((n % 86400) / 3600)
  const m = Math.floor((n % 3600) / 60)
  if (d > 0) return `${d} 天 ${h} 小时`
  if (h > 0) return `${h} 小时 ${m} 分`
  return `${m} 分`
}

/** 运行秒数 → 启动时间（YYYY-MM-DD HH:mm）；null 返回 '未上报' */
export function fmtStartTime(seconds) {
  if (seconds === null || seconds === undefined) return '未上报'
  const n = Number(seconds)
  if (Number.isNaN(n) || n < 0) return '未上报'
  return fmtDateTime(Date.now() - n * 1000)
}

/** 运行秒数 → 启动时间（MM-DD HH:mm，用于详情标题）；null 返回 '未上报' */
export function fmtStartTimeShort(seconds) {
  if (seconds === null || seconds === undefined) return '未上报'
  const n = Number(seconds)
  if (Number.isNaN(n) || n < 0) return '未上报'
  const d = new Date(Date.now() - n * 1000)
  if (Number.isNaN(d.getTime())) return '未上报'
  return `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** 趋势/概要指标格式化：空值统一显示 '—'，避免窄格被“未上报”撑破 */
export function fmtTrendValue(value, { percent = true, unit = '%', digits = 1 } = {}) {
  if (value === null || value === undefined || value === '') return '—'
  const n = Number(value)
  if (!Number.isFinite(n)) return '—'
  return percent ? `${n.toFixed(digits)}%` : `${Math.round(n)}${unit}`
}

/** 百分比 0~100 → 文本；null 返回 '—'（实例详情页沿用） */
export function fmtPercent(v) {
  if (v === null || v === undefined) return '—'
  const n = Number(v)
  if (Number.isNaN(n)) return '—'
  return `${n.toFixed(1)}%`
}

/** 百分比 0~100 → 文本；null 显示「未上报」 */
export function fmtPct(v, digits = 1) {
  if (v === null || v === undefined || v === '') return '未上报'
  const n = Number(v)
  if (!Number.isFinite(n)) return '未上报'
  return `${n.toFixed(digits)}%`
}

/** 百分比紧凑展示：整数省略小数位，例如 82% / 12.5% */
export function fmtPctCompact(v) {
  if (v === null || v === undefined || v === '') return '未上报'
  const n = Number(v)
  if (!Number.isFinite(n)) return '未上报'
  return `${Number(n.toFixed(1))}%`
}

/** 字节数 → 可读（复用 format.fileSize） */
export { fileSize as fmtBytes } from '@/lib/format'

/** 字节数 → 整数 MB 文本；null 返回「未上报」 */
export function fmtMB(v, digits = 0) {
  if (v === null || v === undefined || v === '') return '未上报'
  const n = Number(v)
  if (!Number.isFinite(n)) return '未上报'
  return `${(n / (1024 * 1024)).toFixed(digits)} MB`
}

/** 字节数 → 紧凑 MB 数值（不带单位）；用于 216 / 512 MB 这类组合 */
export function mbNumber(v) {
  if (v === null || v === undefined || v === '') return null
  const n = Number(v)
  if (!Number.isFinite(n)) return null
  return Math.round(n / (1024 * 1024))
}

/** 字节数 → 已用 / 上限 文本 */
export function fmtMBPair(used, max, digits = 0) {
  if (used == null && max == null) return '未上报'
  const u = mbNumber(used)
  const m = mbNumber(max)
  const uText = u == null ? '未上报' : `${(Number(used) / (1024 * 1024)).toFixed(digits)}`
  const mText = m == null ? '未上报' : `${(Number(max) / (1024 * 1024)).toFixed(digits)}`
  return `${uText} / ${mText} MB`
}

/** 计数千分位；null 返回「未上报」 */
export function fmtCount(v) {
  if (v === null || v === undefined || v === '') return '未上报'
  const n = Number(v)
  if (!Number.isFinite(n)) return '未上报'
  return n.toLocaleString('zh-CN')
}

/** 秒数（GC 暂停）→ 文本；null 返回「未上报」 */
export function fmtSeconds(v, digits = 2) {
  if (v === null || v === undefined || v === '') return '未上报'
  const n = Number(v)
  if (!Number.isFinite(n)) return '未上报'
  if (n > 0 && n < 0.01) return '<0.01 s'
  return `${n.toFixed(digits)} s`
}

/** 从 instanceKey（serviceName-host:port）中提取 host:port，用于实例标识展示 */
export function instanceAddress(instanceKey) {
  if (!instanceKey) return ''
  const match = String(instanceKey).match(/^(.+)-([^-]+:\d+)$/)
  return match ? match[2] : String(instanceKey)
}

export const num = (v) => (v === null || v === undefined || v === '' ? 0 : Number(v))