/** 业务枚举与配色映射，全部集中在这里，页面只引用不重复定义 */

export const TASK_STATUS = {
  0: { label: '未开始', tone: 'default', color: '#909399' },
  1: { label: '进行中', tone: 'primary', color: '#409eff' },
  2: { label: '已完成', tone: 'success', color: '#67c23a' },
  // 历史 status=3（已逾期）兼容：由 backendAdapter 按进度回退为 1/0
  3: { label: '进行中', tone: 'primary', color: '#409eff' },
}

export const EXECUTE_STATUS = {
  0: { label: '未开始', tone: 'default' },
  1: { label: '进行中', tone: 'primary' },
  2: { label: '已完成', tone: 'success' },
}

export const PRIORITY = {
  0: { label: '最高', tone: 'danger', color: '#f56c6c' },
  1: { label: '较高', tone: 'warning', color: '#e6a23c' },
  2: { label: '普通', tone: 'primary', color: '#409eff' },
  3: { label: '较低', tone: 'info', color: '#909399' },
  4: { label: '最低', tone: 'default', color: '#909399' },
}

/** 立项之后的执行阶段（后端 run_stage）：2 为历史“中期已通过”，对外统一按“进行中”展示 */
export const RUN_STAGE = {
  1: { label: '进行中', tone: 'primary' },
  2: { label: '进行中', tone: 'primary' },
  3: { label: '已结项', tone: 'success' },
  9: { label: '已终止', tone: 'danger' },
}

/** 可手动维护的执行阶段（只写 1/3/9，不写历史值 2） */
export const RUN_STAGE_EDIT_OPTIONS = [
  { label: '进行中', value: 1 },
  { label: '已结项', value: 3 },
  { label: '已终止', value: 9 },
]

export const runStageMeta = (v) => RUN_STAGE[Number(v)] || RUN_STAGE[1]
export const runStageTone = (v) => runStageMeta(v).tone
export const runStageLabel = (v, fallback) => fallback || runStageMeta(v).label

export const APPLY_STATUS = {
  draft: { label: '草稿', tone: 'default' },
  pending: { label: '审批中', tone: 'warning' },
  approved: { label: '已通过', tone: 'success' },
  rejected: { label: '已驳回', tone: 'danger' },
  withdrawn: { label: '已撤回', tone: 'default' },
}

export const APPROVAL_RESULT = {
  1: { label: '通过', tone: 'success' },
  2: { label: '驳回', tone: 'danger' },
  0: { label: '待处理', tone: 'warning' },
}

/** 项目列表视图页签（对标 ONES）：进行中 = runStage ∈ (1,2)，已结项 = 3，已终止 = 9 */
export const PROJECT_VIEWS = [
  { key: 'all', label: '全部项目', runStage: undefined },
  { key: 'doing', label: '进行中', runStage: 1 },
  { key: 'finished', label: '已结项', runStage: 3 },
  { key: 'terminated', label: '已终止', runStage: 9 },
]

export const COLLEGES = [
  '研发中心',
  '产品中心',
  '市场中心',
  '运维中心',
  '交付中心',
  '技术研发中心',
].map((v) => ({ label: v, value: v }))

export const TASK_STATUS_OPTIONS = [
  { label: '未开始', value: 0 },
  { label: '进行中', value: 1 },
  { label: '已完成', value: 2 },
]

export const PRIORITY_OPTIONS = Object.entries(PRIORITY).map(([value, v]) => ({
  label: v.label,
  value: Number(value),
  dot: `bg-[${v.color}]`,
}))

export const statusOf = (v) => TASK_STATUS[v] || { label: '—', tone: 'default' }
export const priorityOf = (v) => PRIORITY[v] || { label: '—', tone: 'default' }

/** 工作项类型（对标 ONES 的需求 / 任务 / 缺陷） */
export const WORK_ITEM_TYPES = [
  { value: 'REQUIREMENT', label: '需求', tone: 'purple', color: '#6f4fe0' },
  { value: 'TASK', label: '任务', tone: 'primary', color: '#0064ff' },
  { value: 'BUG', label: '缺陷', tone: 'danger', color: '#e52727' },
]

export const WORK_ITEM_TYPE_OPTIONS = WORK_ITEM_TYPES.map((t) => ({ label: t.label, value: t.value }))

export const workItemTypeOf = (v) =>
  WORK_ITEM_TYPES.find((t) => t.value === (v || 'TASK')) || WORK_ITEM_TYPES[1]

/** 工作项固定视图页签（对标 ONES：我负责的 / 我创建的 / 全部） */
export const WORK_ITEM_VIEWS = [
  { key: 'all', label: '全部工作项' },
  { key: 'mine', label: '我负责的' },
  { key: 'created', label: '我创建的' },
]

/** 工作项类型子页签：全部 / 需求 / 任务 / 缺陷 */
export const WORK_ITEM_TYPE_TABS = [
  { key: 'ALL', label: '全部' },
  { key: 'REQUIREMENT', label: '需求' },
  { key: 'TASK', label: '任务' },
  { key: 'BUG', label: '缺陷' },
]

