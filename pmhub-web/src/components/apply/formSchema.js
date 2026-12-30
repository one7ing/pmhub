/** 动态表单字段类型元数据（与后端 FormFieldTypeEnum 对齐） */
export const FIELD_TYPES = [
  { value: 'input', label: '单行文本' },
  { value: 'textarea', label: '多行文本' },
  { value: 'number', label: '数字' },
  { value: 'date', label: '日期' },
  { value: 'dateRange', label: '日期区间' },
  { value: 'select', label: '单选下拉' },
  { value: 'multiSelect', label: '多选' },
  { value: 'upload', label: '附件上传' },
  { value: 'user', label: '人员选择' },
]

export const FIELD_TYPE_LABEL = Object.fromEntries(FIELD_TYPES.map((t) => [t.value, t.label]))

export const FIELD_TYPE_TO_BACKEND = Object.fromEntries(FIELD_TYPES.map((t) => [t.value, t.value]))

export const KEY_PATTERN = /^[a-zA-Z][a-zA-Z0-9_]{0,31}$/

/** 必填与格式校验：返回 { [fieldKey]: message } */
export function validateDynamicForm(schema = [], values = {}) {
  const errors = {}
  schema.forEach((field) => {
    const raw = values?.[field.key]
    const empty =
      raw === undefined ||
      raw === null ||
      raw === '' ||
      (Array.isArray(raw) && (raw.length === 0 || raw.every((v) => v === '' || v === null || v === undefined)))
    if (field.required && empty) {
      errors[field.key] = `请填写${field.label || field.key}`
      return
    }
    if (empty) return
    if (field.type === 'number') {
      const numValue = Number(raw)
      if (!Number.isFinite(numValue)) {
        errors[field.key] = '请输入有效数字'
      } else if (field.key === 'amount' || field.key === 'budget') {
        // 金额类字段（预算申报 amount / 项目申报 budget）必须大于 0 且最多两位小数
        if (numValue <= 0) errors[field.key] = '金额必须大于 0'
        else if (!/^\d+(\.\d{1,2})?$/.test(String(raw).trim())) errors[field.key] = '金额最多保留两位小数'
      }
    } else if (field.type === 'date') {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(String(raw))) errors[field.key] = '日期格式应为 YYYY-MM-DD'
    } else if (field.type === 'dateRange') {
      if (!Array.isArray(raw) || raw.length !== 2 || raw.some((x) => !x)) {
        errors[field.key] = '请选择完整的起止日期'
      } else if (raw[0] > raw[1]) {
        errors[field.key] = '开始日期不能晚于结束日期'
      }
    } else if (field.type === 'select') {
      const opts = field.options || []
      if (opts.length > 0 && !opts.some((o) => String(o.value) === String(raw))) {
        errors[field.key] = '请选择有效选项'
      }
    } else if (field.type === 'multiSelect') {
      if (!Array.isArray(raw)) errors[field.key] = '请选择至少一项'
    } else if (field.type === 'upload') {
      if (!Array.isArray(raw)) errors[field.key] = '附件格式有误'
    } else if (field.type === 'user') {
      if (!/^\d+$/.test(String(raw))) errors[field.key] = '请选择人员'
    }
    if (field.maxLength && typeof raw === 'string' && raw.length > field.maxLength) {
      errors[field.key] = `不能超过 ${field.maxLength} 个字`
    }
  })
  return errors
}

/** 校验字段配置本身（前端即时拦截，后端校验兜底） */
export function validateSchemaDraft(schema = []) {
  if (!schema.length) return '请至少添加一个表单字段'
  if (schema.length > 50) return '表单字段不能超过 50 个'
  const keys = new Set()
  for (const f of schema) {
    if (!f.label || !String(f.label).trim()) return '存在未填写字段名称的字段'
    if (String(f.label).trim().length > 32) return `字段名称「${f.label}」超过 32 个字`
    if (!KEY_PATTERN.test(f.key || '')) return `字段标识「${f.key || ''}」格式不正确，需以字母开头，仅含字母、数字、下划线，≤32 位`
    if (keys.has(f.key)) return `字段标识「${f.key}」重复`
    keys.add(f.key)
    if ((f.type === 'select' || f.type === 'multiSelect') && !['PROJECT', 'DEPT'].includes(f.optionSource)) {
      const opts = f.options || []
      if (!opts.length) return `字段「${f.label}」至少需要一个选项`
      for (const o of opts) {
        if (!o.label || !String(o.label).trim() || !o.value || !String(o.value).trim()) {
          return `字段「${f.label}」存在未填写完整的选项`
        }
      }
    }
    if (f.maxLength !== undefined && f.maxLength !== null && f.maxLength !== '' && f.maxLength !== 0) {
      if (!['input', 'textarea'].includes(f.type)) return `字段「${f.label}」不支持最大长度`
      const n = Number(f.maxLength)
      if (!Number.isInteger(n) || n < 1 || n > 4000) return `字段「${f.label}」最大长度需为 1~4000 的整数`
    }
  }
  return ''
}