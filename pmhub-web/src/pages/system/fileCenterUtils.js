/** 文件管理中心格式化与类型映射工具 */

export const TYPE_LABELS = {
  PROJECT: '项目文件',
  APPLY: '申报附件',
  SYSTEM: '系统文件',
}

export const BIZ_TYPE_LABELS = {
  PROJECT: '项目管理',
  APPLY: '申报审批',
  SYSTEM: '系统管理',
}

export const TYPE_TAG_CLASS = {
  PROJECT: 'project',
  APPLY: 'apply',
  SYSTEM: 'system',
}

/** 文件业务类型 → 实心圆形图标名（未知类型兜底灰蓝系统图标） */
export const TYPE_ICON = {
  PROJECT: 'folder',
  APPLY: 'clipboard',
  SYSTEM: 'server',
}

export function formatBytes(bytes) {
  const n = Number(bytes) || 0
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  if (n < 1024 * 1024 * 1024) return `${(n / 1024 / 1024).toFixed(1)} MB`
  return `${(n / 1024 / 1024 / 1024).toFixed(2)} GB`
}

/** 占用空间拆成数值 + 单位，用于原型里「256 MB」的大小字排版 */
export function formatBytesParts(bytes) {
  const text = formatBytes(bytes)
  const i = text.lastIndexOf(' ')
  if (i < 0) return { value: text, unit: '' }
  return { value: text.slice(0, i), unit: text.slice(i + 1) }
}