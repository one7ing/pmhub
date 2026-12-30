/**
 * 项目动态的轻量展示归一化。
 * 后端当前主要返回 remark/content 整句文案，没有稳定的 actionType/target 字段，
 * 因此这里只做展示层分类和去重，不把中文文案解析伪装成结构化业务事实。
 */

const CATEGORY_RULES = [
  {
    key: 'file',
    label: '文件',
    pattern: /(文件|附件|上传|下载|版本|资料|报告|合同)/,
  },
  {
    key: 'member',
    label: '成员',
    pattern: /(成员|加入|移除|邀请|退出|负责人|角色|权限)/,
  },
  {
    key: 'task',
    label: '工作项',
    pattern: /(任务|工作项|进度|完成|逾期|状态|阶段|截止|工时|指派|执行)/,
  },
  {
    key: 'approval',
    label: '审批',
    pattern: /(申报|审批|同意|驳回|提交|流程|抄送|会签)/,
  },
  {
    key: 'change',
    label: '变更',
    pattern: /(变更|调整|修改|更新|新增|创建|删除)/,
  },
]

export function getActivityCategory(log = {}) {
  const text = [
    log.action,
    log.detail,
    log.title,
    log.module,
    log.bizType,
    log.operationType,
    log.logType,
  ]
    .filter(Boolean)
    .join(' ')

  return CATEGORY_RULES.find((item) => item.pattern.test(text))?.key || 'project'
}

function escapeRegExp(value) {
  return String(value).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

/** 部分日志文案会把操作人姓名拼在句首，而头像旁已经展示了姓名，需要去掉重复前缀。 */
export function getActivityAction(log = {}) {
  let action = String(log.action || log.content || log.remark || '').trim()
  const operator = String(log.operator || log.nickName || '').trim()

  if (operator && action.startsWith(operator)) {
    action = action.replace(new RegExp(`^${escapeRegExp(operator)}\\s*[：:,，]?\\s*`), '')
  }

  return action
}

export function getActivityDetail(log = {}) {
  const action = getActivityAction(log)
  const detail = String(log.detail || '').trim()
  if (!detail || detail.startsWith('[')) return ''
  return detail !== action && !action.includes(detail) && !detail.includes(action) ? detail : ''
}

function formatChangeValue(fieldName, value) {
  if (value === null || value === undefined || value === '') return '空'
  const text = String(value)
  if (/^(?:-?\d+(?:\.\d+)?)$/.test(text)) {
    const number = Number(text)
    const normalized = Number.isInteger(number) ? String(number) : String(Number(number.toFixed(2)))
    return /(进度|率|百分比|占比)/.test(fieldName || '') ? `${normalized}%` : normalized
  }
  return text
}

/** 任务编辑日志的 content 是 JSON 数组，例如 [{fieldName,oldValue,newValue}]。 */
export function getActivityChanges(log = {}) {
  const raw = log.changes || log.content
  const items = Array.isArray(raw)
    ? raw
    : typeof raw === 'string' && raw.trim().startsWith('[')
      ? (() => {
          try {
            return JSON.parse(raw)
          } catch {
            return []
          }
        })()
      : []

  if (!Array.isArray(items)) return []
  return items
    .filter((item) => item && item.fieldName)
    .map((item) => ({
      field: item.field || item.fieldName,
      fieldName: item.fieldName,
      oldValue: formatChangeValue(item.fieldName, item.oldValue),
      newValue: formatChangeValue(item.fieldName, item.newValue),
    }))
    .filter((item) => item.oldValue !== item.newValue)
}
