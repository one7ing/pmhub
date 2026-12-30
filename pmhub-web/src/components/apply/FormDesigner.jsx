import { useMemo, useRef, useState } from 'react'
import {
  Plus,
  ArrowUp,
  ArrowDown,
  Copy,
  Trash2,
  GripVertical,
} from 'lucide-react'
import { Button, Input, Select, Checkbox, Modal, Empty } from '@/ui'
import DynamicForm from './DynamicForm'
import { FIELD_TYPES, FIELD_TYPE_LABEL, validateSchemaDraft } from './formSchema'

function nextFieldKey(fields, prefix = 'field') {
  const used = new Set(fields.map((f) => f.key))
  let i = fields.length + 1
  while (used.has(`${prefix}${i}`)) i += 1
  return `${prefix}${i}`
}

function createField(type, fields) {
  const labelNo = fields.length + 1
  const base = {
    key: nextFieldKey(fields),
    label: `${FIELD_TYPE_LABEL[type] || '字段'}${labelNo}`,
    type,
    required: false,
    placeholder: '',
  }
  if (type === 'select' || type === 'multiSelect') {
    base.options = [{ label: '选项1', value: 'option1' }]
  }
  if (type === 'input' || type === 'textarea') {
    base.maxLength = 200
  }
  return base
}

/**
 * 表单设计器（M1）
 * 左侧：字段列表（拖拽排序、上移/下移/复制/删除）+ 实时预览；右侧：属性面板
 * readOnly：内置类型表单由系统维护，只读展示
 */
export default function FormDesigner({ value = [], onChange, readOnly = false }) {
  const originalKeys = useRef(new Set(value.map((f) => f.key)))
  const [selectedKey, setSelectedKey] = useState(value[0]?.key || null)
  const [addOpen, setAddOpen] = useState(false)
  const [previewValue, setPreviewValue] = useState({})
  const [previewErrors, setPreviewErrors] = useState({})
  const [dragKey, setDragKey] = useState(null)

  const fields = value || []
  const selected = fields.find((f) => f.key === selectedKey) || null
  const selectedIndex = fields.findIndex((f) => f.key === selectedKey)
  const isNewField = selected ? !originalKeys.current.has(selected.key) : false

  const emit = (next) => {
    onChange?.(next)
    setPreviewErrors({})
  }

  const patchField = (key, patch) => {
    emit(fields.map((f) => (f.key === key ? { ...f, ...patch } : f)))
  }

  const changeKey = (oldKey, newKey) => {
    emit(fields.map((f) => (f.key === oldKey ? { ...f, key: newKey } : f)))
    if (selectedKey === oldKey) setSelectedKey(newKey)
  }

  const addField = (type) => {
    const field = createField(type, fields)
    emit([...fields, field])
    setSelectedKey(field.key)
    setAddOpen(false)
  }

  const removeField = (key) => {
    const idx = fields.findIndex((f) => f.key === key)
    const next = fields.filter((f) => f.key !== key)
    emit(next)
    if (selectedKey === key) {
      const fallback = next[Math.min(idx, next.length - 1)]
      setSelectedKey(fallback?.key || null)
    }
  }

  const moveField = (from, to) => {
    if (to < 0 || to >= fields.length || from === to) return
    const next = [...fields]
    const [item] = next.splice(from, 1)
    next.splice(to, 0, item)
    emit(next)
  }

  const duplicateField = (field) => {
    const idx = fields.findIndex((f) => f.key === field.key)
    const copy = {
      ...field,
      key: nextFieldKey(fields, field.key.replace(/\d+$/, '') || 'field'),
      label: `${field.label} 副本`,
      options: field.options ? field.options.map((o) => ({ ...o })) : undefined,
    }
    const next = [...fields]
    next.splice(idx + 1, 0, copy)
    emit(next)
    setSelectedKey(copy.key)
  }

  const handleDrop = (targetKey) => {
    if (!dragKey || dragKey === targetKey) {
      setDragKey(null)
      return
    }
    const from = fields.findIndex((f) => f.key === dragKey)
    const to = fields.findIndex((f) => f.key === targetKey)
    moveField(from, to)
    setDragKey(null)
  }

  const changeType = (type) => {
    if (!selected) return
    const patch = { type }
    if (type === 'select' || type === 'multiSelect') {
      if (!selected.options?.length) patch.options = [{ label: '选项1', value: 'option1' }]
    } else {
      patch.options = undefined
    }
    if (type !== 'input' && type !== 'textarea') {
      patch.maxLength = undefined
    } else if (!selected.maxLength) {
      patch.maxLength = 200
    }
    patchField(selected.key, patch)
  }

  const updateOptions = (options) => patchField(selected.key, { options })

  const schemaError = useMemo(() => validateSchemaDraft(fields), [fields])

  return (
    <div className={readOnly ? '' : 'grid gap-4 lg:grid-cols-[minmax(0,1fr)_300px]'}>
      <div className="min-w-0 space-y-4">
        <div className="overflow-hidden rounded-[6px] border border-line-2 bg-surface-card">
          <div className="flex items-center justify-between border-b border-line-2 bg-surface-header px-3 py-2">
            <div className="flex items-center gap-2 text-[13px] font-medium text-ink-1">
              表单字段
              <span className="rounded-[4px] bg-surface-hover px-1.5 text-2xs font-normal text-ink-3">{fields.length} 个</span>
            </div>
            {!readOnly && (
              <Button size="sm" variant="primary" icon={Plus} onClick={() => setAddOpen(true)}>
                添加字段
              </Button>
            )}
          </div>

          {fields.length === 0 ? (
            <Empty
              title="还没有表单字段"
              description={readOnly ? '该类型未配置表单字段' : '点击右上角「添加字段」开始设计申报表单'}
            />
          ) : (
            <div className="divide-y divide-line-3">
              {fields.map((field, idx) => {
                const active = field.key === selectedKey
                return (
                  <div
                    key={field.key}
                    draggable={!readOnly}
                    onDragStart={() => !readOnly && setDragKey(field.key)}
                    onDragOver={(e) => !readOnly && e.preventDefault()}
                    onDrop={() => !readOnly && handleDrop(field.key)}
                    onClick={() => setSelectedKey(field.key)}
                    className={
                      'flex cursor-pointer items-center gap-2 px-3 py-2.5 transition-colors ' +
                      (active ? 'bg-brand-50/70' : 'hover:bg-surface-hover')
                    }
                  >
                    {!readOnly && <GripVertical size={14} className="shrink-0 cursor-grab text-ink-4" />}
                    <span className="w-5 shrink-0 text-center text-2xs tabular-nums text-ink-3">{idx + 1}</span>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5">
                        <span className="truncate text-[13px] font-medium text-ink-1">{field.label || '未命名字段'}</span>
                        {field.required && <span className="text-xs text-danger">*</span>}
                      </div>
                      <div className="mt-0.5 flex items-center gap-2 text-2xs text-ink-3">
                        <span>{field.key}</span>
                        <span className="rounded-[3px] bg-surface-hover px-1 text-ink-2">{FIELD_TYPE_LABEL[field.type] || field.type}</span>
                      </div>
                    </div>
                    {!readOnly && (
                      <div className="flex shrink-0 items-center gap-0.5" onClick={(e) => e.stopPropagation()}>
                        <button
                          type="button"
                          title="上移"
                          disabled={idx === 0}
                          onClick={() => moveField(idx, idx - 1)}
                          className="rounded p-1 text-ink-3 hover:bg-surface-card hover:text-ink-1 disabled:opacity-30"
                        >
                          <ArrowUp size={13} />
                        </button>
                        <button
                          type="button"
                          title="下移"
                          disabled={idx === fields.length - 1}
                          onClick={() => moveField(idx, idx + 1)}
                          className="rounded p-1 text-ink-3 hover:bg-surface-card hover:text-ink-1 disabled:opacity-30"
                        >
                          <ArrowDown size={13} />
                        </button>
                        <button
                          type="button"
                          title="复制"
                          onClick={() => duplicateField(field)}
                          className="rounded p-1 text-ink-3 hover:bg-surface-card hover:text-ink-1"
                        >
                          <Copy size={13} />
                        </button>
                        <button
                          type="button"
                          title="删除"
                          onClick={() => removeField(field.key)}
                          className="rounded p-1 text-ink-3 hover:bg-danger/10 hover:text-danger"
                        >
                          <Trash2 size={13} />
                        </button>
                      </div>
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </div>

        <div className="rounded-[6px] border border-line-2 bg-surface-card">
          <div className="flex items-center justify-between border-b border-line-2 bg-surface-header px-3 py-2">
            <span className="text-[13px] font-medium text-ink-1">实时预览</span>
            <span className="text-2xs text-ink-3">
              {readOnly ? '只读展示' : '预览区仅用于查看效果，不会提交数据'}
            </span>
          </div>
          <div className="p-4">
            <DynamicForm
              schema={fields}
              value={previewValue}
              onChange={setPreviewValue}
              errors={previewErrors}
              onValidate={(errs) => setPreviewErrors(errs)}
              readOnly={readOnly}
            />
          </div>
        </div>
      </div>

      {!readOnly && (
        <div className="lg:sticky lg:top-3 lg:self-start">
          <div className="rounded-[6px] border border-line-2 bg-surface-card">
            <div className="border-b border-line-2 bg-surface-header px-3 py-2 text-[13px] font-medium text-ink-1">
              字段属性
            </div>
            {!selected ? (
              <div className="px-4 py-10 text-center text-xs text-ink-3">选择左侧字段后可编辑属性</div>
            ) : (
              <div className="space-y-3.5 p-4">
                <div>
                  <label className="mb-1 block text-xs text-ink-2">字段名称 <span className="text-danger">*</span></label>
                  <Input
                    value={selected.label}
                    maxLength={32}
                    placeholder="例如：申报金额"
                    onChange={(e) => patchField(selected.key, { label: e.target.value })}
                  />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-ink-2">字段标识 <span className="text-danger">*</span></label>
                  <Input
                    value={selected.key}
                    disabled={!isNewField}
                    placeholder="英文字母开头，如 amount"
                    onChange={(e) => changeKey(selected.key, e.target.value)}
                  />
                  <div className="mt-1 text-2xs text-ink-3">
                    {isNewField ? '字母开头，可含字母/数字/下划线，≤32位' : '已保存字段的标识不可修改'}
                  </div>
                </div>
                <div>
                  <label className="mb-1 block text-xs text-ink-2">字段类型</label>
                  <Select
                    value={selected.type}
                    options={FIELD_TYPES}
                    clearable={false}
                    onChange={changeType}
                  />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-ink-2">提示文字</label>
                  <Input
                    value={selected.placeholder || ''}
                    maxLength={100}
                    placeholder="输入框内的引导提示"
                    onChange={(e) => patchField(selected.key, { placeholder: e.target.value })}
                  />
                </div>
                <Checkbox
                  checked={!!selected.required}
                  label="必填字段"
                  onChange={(v) => patchField(selected.key, { required: v })}
                />

                {['input', 'textarea'].includes(selected.type) && (
                  <div>
                    <label className="mb-1 block text-xs text-ink-2">最大长度</label>
                    <Input
                      type="number"
                      min={1}
                      max={4000}
                      value={selected.maxLength ?? ''}
                      placeholder="1~4000，留空不限制"
                      onChange={(e) =>
                        patchField(selected.key, {
                          maxLength: e.target.value === '' ? undefined : Number(e.target.value),
                        })
                      }
                    />
                  </div>
                )}

                {['select', 'multiSelect'].includes(selected.type) && (
                  <div>
                    <div className="mb-1.5 flex items-center justify-between">
                      <label className="text-xs text-ink-2">选项配置 <span className="text-danger">*</span></label>
                      {!['PROJECT', 'DEPT'].includes(selected.optionSource) && (
                        <button
                          type="button"
                          className="inline-flex items-center gap-0.5 text-xs text-brand-500 hover:text-brand-600"
                          onClick={() =>
                            updateOptions([
                              ...(selected.options || []),
                              { label: `选项${(selected.options?.length || 0) + 1}`, value: `option${(selected.options?.length || 0) + 1}` },
                            ])
                          }
                        >
                          <Plus size={12} /> 添加选项
                        </button>
                      )}
                    </div>
                    {selected.optionSource === 'PROJECT' || selected.optionSource === 'DEPT' ? (
                      <div className="rounded-[5px] border border-dashed border-line-1 bg-surface-header px-2.5 py-2 text-2xs text-ink-3">
                        {selected.optionSource === 'DEPT'
                          ? '选项由系统部门目录动态加载（optionSource=DEPT），无需手动维护。'
                          : '选项由系统项目列表动态加载（optionSource=PROJECT），无需手动维护。'}
                      </div>
                    ) : (
                      <div className="space-y-1.5">
                        {(selected.options || []).map((opt, i) => (
                          <div key={i} className="flex items-center gap-1.5">
                            <Input
                              value={opt.label}
                              placeholder="显示名"
                              onChange={(e) => {
                                const next = [...(selected.options || [])]
                                next[i] = { ...opt, label: e.target.value }
                                updateOptions(next)
                              }}
                            />
                            <Input
                              value={opt.value}
                              placeholder="值"
                              onChange={(e) => {
                                const next = [...(selected.options || [])]
                                next[i] = { ...opt, value: e.target.value }
                                updateOptions(next)
                              }}
                            />
                            <button
                              type="button"
                              title="删除选项"
                              disabled={(selected.options || []).length <= 1}
                              onClick={() => updateOptions((selected.options || []).filter((_, j) => j !== i))}
                              className="shrink-0 rounded p-1 text-ink-3 hover:bg-danger/10 hover:text-danger disabled:opacity-30"
                            >
                              <Trash2 size={13} />
                            </button>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}

                {schemaError && (
                  <div className="rounded-[5px] border border-danger/30 bg-danger/5 px-2.5 py-2 text-xs text-danger">
                    {schemaError}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {readOnly && schemaError && (
        <div className="rounded-[5px] border border-warning/30 bg-warning/5 px-2.5 py-2 text-xs text-warning">{schemaError}</div>
      )}

      <Modal
        open={addOpen}
        onClose={() => setAddOpen(false)}
        title="添加表单字段"
        subtitle="选择字段类型，添加后可在右侧属性面板修改名称、标识与校验"
        width={560}
        footer={<Button onClick={() => setAddOpen(false)}>关闭</Button>}
      >
        <div className="grid grid-cols-2 gap-2.5 pb-1 sm:grid-cols-3">
          {FIELD_TYPES.map((t) => (
            <button
              key={t.value}
              type="button"
              onClick={() => addField(t.value)}
              className="group flex flex-col items-start gap-1 rounded-[6px] border border-line-1 bg-surface-card px-3 py-2.5 text-left transition-colors hover:border-brand-400 hover:bg-brand-50"
            >
              <span className="text-[13px] font-medium text-ink-1 group-hover:text-brand-600">{t.label}</span>
              <span className="text-2xs text-ink-3">{FIELD_TYPE_HINT[t.value]}</span>
            </button>
          ))}
        </div>
      </Modal>
    </div>
  )
}

const FIELD_TYPE_HINT = {
  input: '姓名、标题等短文本',
  textarea: '事由、说明等长文本',
  number: '金额、数量等数值',
  date: '单个日期',
  dateRange: '起止时间段',
  select: '下拉选项单选',
  multiSelect: '多个选项标签',
  upload: '附件与证明材料',
  user: '从系统用户中选择',
}