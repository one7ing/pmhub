/**
 * 测试管理共用的枚举与展示规则。
 * 后端只存英文枚举，中文名与配色统一在这里定义，页面不再各自写一套映射。
 */
import { useEffect, useState } from 'react'
import { testPlanPropertyConfigApi } from '@/api/test'

export const PRIORITY = {
  P0: { label: 'P0', tone: 'danger' },
  P1: { label: 'P1', tone: 'warning' },
  P2: { label: 'P2', tone: 'primary' },
  P3: { label: 'P3', tone: 'default' },
}

export const PRIORITY_OPTIONS = Object.keys(PRIORITY).map((v) => ({ label: `${v}`, value: v }))

export const CASE_TYPE = {
  FUNC: '功能',
  API: '接口',
  PERF: '性能',
  COMPAT: '兼容',
}

export const CASE_TYPE_OPTIONS = Object.entries(CASE_TYPE).map(([value, label]) => ({ label, value }))

export const STAGE = {
  UNIT: '单元测试',
  INTEGRATION: '集成测试',
  SYSTEM: '系统测试',
  RELEASE: '验收测试',
  REGRESSION: '回归测试',
}

export const STAGE_OPTIONS = Object.entries(STAGE).map(([value, label]) => ({ label, value }))

// 测试阶段选项来自「计划属性」配置，页面共用内存缓存，保存配置后调用 invalidateStageOptionsCache 刷新
let stageOptionsCache = null
let stageOptionsPromise = null

export const invalidateStageOptionsCache = () => {
  stageOptionsCache = null
  stageOptionsPromise = null
}

export function loadStageOptions(force = false) {
  if (force) invalidateStageOptionsCache()
  if (stageOptionsCache) return Promise.resolve(stageOptionsCache)
  if (!stageOptionsPromise) {
    stageOptionsPromise = testPlanPropertyConfigApi()
      .then((r) => {
        const list = (r?.stageOptions || []).filter((o) => o?.value && o?.label)
        if (list.length) stageOptionsCache = list
        return stageOptionsCache || STAGE_OPTIONS
      })
      .catch(() => STAGE_OPTIONS)
      .finally(() => {
        stageOptionsPromise = null
      })
  }
  return stageOptionsPromise
}

/** 动态测试阶段选项：未配置或加载失败回退内置 5 项，历史阶段值仍能显示 */
export function useStageOptions() {
  const [options, setOptions] = useState(stageOptionsCache || STAGE_OPTIONS)
  useEffect(() => {
    let active = true
    loadStageOptions().then((list) => {
      if (active) setOptions(list)
    })
    return () => {
      active = false
    }
  }, [])
  const labelOf = (stage) => options.find((o) => o.value === stage)?.label || STAGE[stage] || stage || '—'
  return { options: options.length ? options : STAGE_OPTIONS, labelOf }
}

export const PLAN_STATUS = {
  NOT_STARTED: { label: '未开始', tone: 'default' },
  IN_PROGRESS: { label: '进行中', tone: 'primary' },
  DONE: { label: '已完成', tone: 'success' },
}

export const PLAN_STATUS_OPTIONS = Object.entries(PLAN_STATUS).map(([value, v]) => ({
  label: v.label,
  value,
}))

/** 执行结果：顺序固定，列表与分布条都按这个顺序取色，避免同一结果在不同页面颜色不一致 */
export const RESULT = {
  PASS: { label: '通过', short: '通过', tone: 'success', color: '#67c23a' },
  FAIL: { label: '失败', short: '失败', tone: 'danger', color: '#f56c6c' },
  BLOCKED: { label: '阻塞', short: '阻塞', tone: 'warning', color: '#e6a23c' },
  SKIPPED: { label: '跳过', short: '跳过', tone: 'default', color: '#909399' },
  NOT_EXECUTED: { label: '未执行', short: '未执行', tone: 'default', color: '#dcdfe6' },
}

export const RESULT_KEYS = ['PASS', 'FAIL', 'BLOCKED', 'SKIPPED', 'NOT_EXECUTED']

/** 可选的执行结果（未执行用于退回，也可用于批量设置） */
export const RESULT_ACTIONS = ['PASS', 'FAIL', 'BLOCKED', 'SKIPPED', 'NOT_EXECUTED']

export const EXEC_RESULT_ACTIONS = ['PASS', 'FAIL', 'BLOCKED', 'SKIPPED']

export const resultOf = (key) => RESULT[key] || RESULT.NOT_EXECUTED

/** 通过率口径与后端一致：通过 / 已执行，没执行过显示 0.00 */
export const passRateText = (rate) => `${Number(rate || 0).toFixed(2)}%`

/** 用例属性类型（与后端 TestCasePropertyService 一致） */
export const PROP_TYPE = {
  TEXT: '单行文本',
  LONGTEXT: '多行文本',
  RICHTEXT: '富文本',
  USER: '单选成员',
  SELECT: '单选菜单',
  MULTI_SELECT: '多选菜单',
  DATETIME: '时间',
  NUMBER: '数字',
}

export const PROP_TYPE_OPTIONS = Object.entries(PROP_TYPE).map(([value, label]) => ({ value, label }))

/** 计划自定义属性类型（与后端 TestPlanPropertyService 一致） */
export const PLAN_PROP_TYPE = {
  TEXT: '单行文本',
  NUMBER: '数字',
  SELECT: '单选菜单',
}

export const PLAN_PROP_TYPE_OPTIONS = Object.entries(PLAN_PROP_TYPE).map(([value, label]) => ({ value, label }))

/** 工作项（对接 pmhub_project_task） */
export const WORK_ITEM_TYPE = {
  REQUIREMENT: { label: '需求', tone: 'primary' },
  TASK: { label: '任务', tone: 'info' },
  BUG: { label: '缺陷', tone: 'danger' },
}

export const WORK_ITEM_TYPE_OPTIONS = Object.entries(WORK_ITEM_TYPE).map(([value, v]) => ({
  value,
  label: v.label,
}))

export const WORK_ITEM_PRIORITY = ['最高', '较高', '普通', '较低', '最低']

export const WORK_ITEM_PRIORITY_OPTIONS = WORK_ITEM_PRIORITY.map((label, value) => ({
  value,
  label: `${value} - ${label}`,
}))

export const workItemPriorityName = (p) => WORK_ITEM_PRIORITY[Number(p)] || '普通'

export const WORK_ITEM_STATUS = ['未开始', '进行中', '已完成', '已逾期']

export const workItemStatusName = (s) => WORK_ITEM_STATUS[Number(s)] || '未开始'

/** 报告模板组件 */
export const COMPONENT_TYPE = {
  OVERVIEW: '概览',
  CASE_RESULT_DIST: '测试用例结果分布',
  CASE_MODULE_DIST: '测试用例所属模块分布',
  DEFECT_PRIORITY_DIST: '缺陷优先级分布',
  DEFECT_LIST: '关联缺陷列表',
  RICH_TEXT: '富文本模板',
}

export const SYSTEM_COMPONENTS = [
  'OVERVIEW',
  'CASE_RESULT_DIST',
  'CASE_MODULE_DIST',
  'DEFECT_PRIORITY_DIST',
  'DEFECT_LIST',
]

export const MATRIX_ROWS = [
  { key: 'stepActual', label: '步骤实际结果' },
  { key: 'remark', label: '执行结果备注' },
  { key: 'needDefect', label: '至少关联 1 个缺陷' },
]

/** 权限配置说明（用例库 5 项，与后端 TestAccessGuard 一致） */
export const LIBRARY_PERM_DESC = {
  VIEW: '允许成员查看用例库中的功能模块和用例信息',
  CREATE: '允许成员在用例库中新建用例',
  EDIT: '允许成员编辑用例、导入用例',
  DELETE: '允许成员删除用例、彻底删除回收站用例',
  MANAGE_MODULE: '允许成员新建、重命名、移动、删除功能模块',
}

/** 时间展示：后端 Date 可能序列化为字符串或时间戳，统一成 yyyy-MM-dd HH:mm */
export const fmtTime = (v, withSeconds = false) => {
  if (!v) return '—'
  if (typeof v === 'string') {
    const s = v.replace('T', ' ')
    return withSeconds ? s.slice(0, 19) : s.slice(0, 16)
  }
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return '—'
  const p = (n) => String(n).padStart(2, '0')
  const base = `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
  return withSeconds ? `${base}:${p(d.getSeconds())}` : base
}

export const fmtDate = (v) => {
  if (!v) return ''
  if (typeof v === 'string') return v.slice(0, 10)
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 把后端分布 Map {PASS:1,...} 转成图表数据 [{name,value}]（过滤 0，保证环形图有色块） */
export const distributionChartData = (distribution) =>
  RESULT_KEYS.map((k) => ({ name: RESULT[k].label, value: Number(distribution?.[k] || 0) })).filter((d) => d.value > 0)

/**
 * 结果分布缩略条：表格一行里展示 5 类结果的比例，
 * 比再放一张图更省空间，也不会让列表变成图表墙。
 */
export function DistributionBar({ distribution = {}, width = 168 }) {
  const total = RESULT_KEYS.reduce((s, k) => s + Number(distribution[k] || 0), 0)
  if (!total) {
    return <span className="text-xs text-ink-5">暂无用例</span>
  }
  return (
    <div className="flex items-center gap-2">
      <div
        className="flex overflow-hidden rounded-sm"
        style={{ width, height: 8 }}
        title={RESULT_KEYS.map((k) => `${RESULT[k].label} ${Number(distribution[k] || 0)}`).join(' / ')}
      >
        {RESULT_KEYS.map((k) => {
          const v = Number(distribution[k] || 0)
          if (!v) return null
          return <span key={k} style={{ width: `${(v / total) * 100}%`, background: RESULT[k].color }} />
        })}
      </div>
      <span className="text-2xs tabular-nums text-ink-4">{total}</span>
    </div>
  )
}

/** 进度条：已测 / 总数 */
export function ExecProgress({ executed = 0, total = 0, width = 140 }) {
  const percent = total > 0 ? Math.min(100, Math.round((executed / total) * 100)) : 0
  return (
    <div className="flex items-center gap-2">
      <div className="overflow-hidden rounded-full bg-line-3" style={{ width, height: 6 }}>
        <span className="block h-full rounded-full bg-brand-500 transition-[width] duration-300" style={{ width: `${percent}%` }} />
      </div>
      <span className="text-xs tabular-nums text-ink-3">
        {executed}/{total}
      </span>
    </div>
  )
}