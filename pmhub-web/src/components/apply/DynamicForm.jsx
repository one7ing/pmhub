import { useEffect, useMemo, useState } from 'react'
import { Upload, X, Paperclip } from 'lucide-react'
import { Input, Textarea, Select, Button } from '@/ui'
import { userListApi } from '@/api/system'
import { applyFileUploadApi } from '@/api/task'
import { approvalDeptOptionsApi } from '@/api/apply'
import { validateDynamicForm } from './formSchema'

/**
 * 动态表单字段渲染组件（M1）
 * schema: FormFieldDTO[]，value: Record<string, any>，onChange 透传整份表单值
 * 字段类型：input / textarea / number / date / dateRange / select / multiSelect / upload / user
 */
export function DynamicField({ field, value, onChange, readOnly = false, error, userOptions = [], projectOptions = [], deptOptions = [], fileNames = {} }) {
  const setValue = (next) => onChange?.(next)
  const placeholder = field.placeholder || `请输入${field.label || ''}`
  // 动态下拉来源：PROJECT 取项目列表，DEPT 取真实部门目录，其余走 schema 静态选项
  const options = field.optionSource === 'PROJECT'
    ? projectOptions.map((p) => ({
        label: `${p.projectName}${p.budget !== null && p.budget !== undefined && p.budget !== '' ? `（当前预算 ￥${Number(p.budget).toLocaleString()}）` : ''}`,
        value: String(p.projectId),
      }))
    : field.optionSource === 'DEPT'
      ? deptOptions.map((d) => ({ label: d.deptName, value: String(d.deptId) }))
      : (field.options || []).map((o) => ({ label: o.label, value: o.value }))

  if (field.type === 'textarea') {
    return (
      <Textarea
        value={value || ''}
        rows={3}
        maxLength={field.maxLength || undefined}
        placeholder={readOnly ? '' : placeholder}
        disabled={readOnly}
        onChange={(e) => setValue(e.target.value)}
      />
    )
  }

  if (field.type === 'number') {
    const isMoney = field.key === 'amount' || field.key === 'budget'
    return (
      <Input
        type="number"
        value={value ?? ''}
        min={isMoney ? '0.01' : undefined}
        step={isMoney ? '0.01' : undefined}
        placeholder={readOnly ? '' : placeholder}
        disabled={readOnly}
        onChange={(e) => setValue(e.target.value === '' ? undefined : e.target.value)}
      />
    )
  }

  if (field.type === 'date') {
    return (
      <Input
        type="date"
        value={value || ''}
        disabled={readOnly}
        onChange={(e) => setValue(e.target.value || undefined)}
      />
    )
  }

  if (field.type === 'dateRange') {
    const range = Array.isArray(value) ? value : ['', '']
    const update = (index, v) => {
      const next = [...range]
      next[index] = v || ''
      setValue(next.some(Boolean) ? next : undefined)
    }
    return (
      <div className="flex items-center gap-2">
        <Input type="date" value={range[0] || ''} disabled={readOnly} onChange={(e) => update(0, e.target.value)} />
        <span className="shrink-0 text-xs text-ink-3">至</span>
        <Input type="date" value={range[1] || ''} disabled={readOnly} onChange={(e) => update(1, e.target.value)} />
      </div>
    )
  }

  if (field.type === 'select') {
    return (
      <Select
        value={value ?? null}
        options={options}
        placeholder={placeholder}
        disabled={readOnly}
        clearable={false}
        onChange={(v) => setValue(v ?? undefined)}
      />
    )
  }

  if (field.type === 'multiSelect') {
    const selected = Array.isArray(value) ? value : []
    const toggle = (v) => {
      const next = selected.includes(v) ? selected.filter((x) => x !== v) : [...selected, v]
      setValue(next.length ? next : undefined)
    }
    if (readOnly) {
      const labels = selected.map((v) => options.find((o) => String(o.value) === String(v))?.label || String(v))
      return <div className="text-[13px] text-ink-1">{labels.length ? labels.join('、') : '—'}</div>
    }
    return (
      <div className="flex flex-wrap gap-2">
        {options.length === 0 && <span className="text-xs text-ink-3">暂无可选项</span>}
        {options.map((o) => {
          const active = selected.some((x) => String(x) === String(o.value))
          return (
            <button
              key={o.value}
              type="button"
              onClick={() => toggle(o.value)}
              className={
                'inline-flex h-7 items-center gap-1.5 rounded-[5px] border px-2.5 text-xs transition-colors ' +
                (active
                  ? 'border-brand-500 bg-brand-50 text-brand-600'
                  : 'border-line-1 bg-surface-card text-ink-2 hover:border-brand-300')
              }
            >
              {active && <span className="h-1.5 w-1.5 rounded-full bg-brand-500" />}
              {o.label}
            </button>
          )
        })}
      </div>
    )
  }

  if (field.type === 'user') {
    const userOpts = userOptions.map((u) => ({
      label: u.nickName || u.userName || String(u.userId),
      value: String(u.userId),
    }))
    const selected = userOpts.find((o) => String(o.value) === String(value))
    if (readOnly) {
      return <div className="text-[13px] text-ink-1">{selected ? selected.label : value ? `用户 ${value}` : '—'}</div>
    }
    return (
      <Select
        value={value === undefined || value === null ? null : String(value)}
        options={userOpts}
        placeholder="请选择人员"
        clearable
        onChange={(v) => setValue(v ?? undefined)}
      />
    )
  }

  if (field.type === 'upload') {
    const files = Array.isArray(value) ? value : []
    return <UploadField field={field} files={files} readOnly={readOnly} onChange={setValue} error={error} fileNames={fileNames} />
  }

  return (
    <Input
      value={value || ''}
      maxLength={field.maxLength || undefined}
      placeholder={readOnly ? '' : placeholder}
      disabled={readOnly}
      onChange={(e) => setValue(e.target.value)}
    />
  )
}

/** 附件上传字段：表单只保存文件 id 列表，展示名仅在本组件会话内保留 */
function UploadField({ field, files, readOnly, onChange, error, fileNames = {} }) {
  const [names, setNames] = useState({})
  const [uploading, setUploading] = useState(false)

  // 回填草稿时用已知文件 id -> 文件名展示，避免只显示一段 id
  useEffect(() => {
    if (!fileNames) return
    setNames((prev) => ({ ...fileNames, ...prev }))
  }, [fileNames])

  const handlePick = async (e) => {
    const picked = Array.from(e.target.files || [])
    e.target.value = ''
    if (!picked.length) return
    setUploading(true)
    const added = []
    try {
      for (const file of picked) {
        const res = await applyFileUploadApi(file)
        const id = res?.id || res?.fileId
        if (id) {
          added.push(String(id))
          setNames((prev) => ({ ...prev, [String(id)]: file.name }))
        }
      }
      if (added.length) onChange([...files, ...added])
    } finally {
      setUploading(false)
    }
  }

  const remove = (id) => onChange(files.filter((x) => String(x) !== String(id)))

  return (
    <div>
      {files.length > 0 && (
        <div className="mb-2 flex flex-wrap gap-2">
          {files.map((id) => (
            <span
              key={id}
              className="inline-flex max-w-full items-center gap-1.5 rounded-[5px] border border-line-1 bg-surface-header px-2 py-1 text-xs text-ink-2"
            >
              <Paperclip size={12} className="shrink-0 text-ink-3" />
              <span className="truncate">{names[id] || `附件 ${String(id).slice(0, 8)}`}</span>
              {!readOnly && (
                <button type="button" onClick={() => remove(id)} className="text-ink-4 hover:text-danger" aria-label="移除附件">
                  <X size={12} />
                </button>
              )}
            </span>
          ))}
        </div>
      )}
      {!readOnly && (
        <label
          className={
            'inline-flex h-8 cursor-pointer items-center gap-1.5 rounded-[5px] border border-dashed px-3 text-xs transition-colors ' +
            (error ? 'border-danger text-danger' : 'border-line-1 text-ink-2 hover:border-brand-400 hover:text-brand-500')
          }
        >
          <Upload size={13} />
          {uploading ? '上传中…' : field.placeholder || '点击上传附件'}
          <input type="file" multiple className="hidden" disabled={uploading} onChange={handlePick} />
        </label>
      )}
    </div>
  )
}

/**
 * 动态表单：按 schema 渲染全部字段，必填与格式错误由外部传入 errors 或内置校验展示。
 * 只读模式用于历史单据、内置类型表单查看。
 */
export default function DynamicForm({
  schema = [],
  value = {},
  onChange,
  readOnly = false,
  errors = {},
  userOptions,
  onValidate,
  fileNames = {},
  projectOptions = [],
  onFieldChange,
  className = '',
}) {
  const [users, setUsers] = useState(userOptions || [])
  const [depts, setDepts] = useState([])
  const [localErrors, setLocalErrors] = useState({})
  const showErrors = Object.keys(errors || {}).length ? errors : localErrors

  const needUser = useMemo(() => schema.some((f) => f.type === 'user'), [schema])
  const needDept = useMemo(() => schema.some((f) => f.optionSource === 'DEPT'), [schema])

  useEffect(() => {
    if (!needDept) return undefined
    let alive = true
    approvalDeptOptionsApi()
      .then((list) => {
        if (alive) setDepts(Array.isArray(list) ? list : [])
      })
      .catch(() => {
        if (alive) setDepts([])
      })
    return () => {
      alive = false
    }
  }, [needDept])

  useEffect(() => {
    if (userOptions) {
      setUsers(userOptions)
      return undefined
    }
    if (!needUser) return undefined
    let alive = true
    userListApi({ pageNum: 1, pageSize: 200 })
      .then((res) => {
        if (alive) setUsers(res?.list || [])
      })
      .catch(() => {})
    return () => {
      alive = false
    }
  }, [needUser, userOptions])

  const patch = (field, v) => {
    const next = { ...value, [field.key]: v }
    onChange?.(next)
    onFieldChange?.(field, v, next)
    if (Object.keys(localErrors).length) {
      setLocalErrors((prev) => {
        const copy = { ...prev }
        delete copy[field.key]
        return copy
      })
    }
  }

  const validate = () => {
    const errs = validateDynamicForm(schema, value)
    setLocalErrors(errs)
    onValidate?.(errs)
    return Object.keys(errs).length === 0
  }

  if (!schema.length) {
    return <div className="rounded-[6px] border border-dashed border-line-1 px-4 py-8 text-center text-xs text-ink-3">该表单暂无字段</div>
  }

  return (
    <div className={'grid gap-x-4 gap-y-4 sm:grid-cols-2 ' + className}>
      {schema.map((field) => {
        const wide = field.type === 'textarea' || field.type === 'dateRange' || field.type === 'upload' || field.type === 'multiSelect'
        const err = showErrors[field.key]
        return (
          <div key={field.key} className={wide ? 'sm:col-span-2' : ''}>
            <label className="mb-1.5 flex items-center gap-1 text-[13px] text-ink-2">
              {field.required && <span className="text-danger">*</span>}
              <span>{field.label || field.key}</span>
            </label>
            <DynamicField
              field={field}
              value={value?.[field.key]}
              onChange={(v) => patch(field, v)}
              readOnly={readOnly}
              error={err}
              userOptions={users}
              projectOptions={projectOptions}
              deptOptions={depts}
              fileNames={fileNames}
            />
            {err && <div className="mt-1 text-xs text-danger">{err}</div>}
          </div>
        )
      })}
      {!readOnly && onValidate && (
        <div className="sm:col-span-2">
          <Button size="sm" variant="default" onClick={validate}>校验填写</Button>
        </div>
      )}
    </div>
  )
}