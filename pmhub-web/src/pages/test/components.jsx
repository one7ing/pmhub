import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Bold, Italic, List, ListOrdered, Underline } from 'lucide-react'
import { Button, Checkbox, Field, Input, Modal, SearchInput, Select, Tag, Textarea, toast } from '@/ui'
import { projectAllApi } from '@/api/project'
import { taskListApi } from '@/api/task'
import { roleOptionApi, userListApi } from '@/api/system'
import { testPlanPropertyConfigApi, testPlanSaveApi, testLibrarySaveApi } from '@/api/test'
import {
  STAGE_OPTIONS,
  WORK_ITEM_PRIORITY_OPTIONS,
  WORK_ITEM_STATUS,
  WORK_ITEM_TYPE,
  WORK_ITEM_TYPE_OPTIONS,
  workItemPriorityName,
} from './shared.jsx'

/** 去掉 script / 事件属性，富文本只用于内部说明展示 */
export function sanitizeHtml(html) {
  return String(html || '')
    .replace(/<script[\s\S]*?<\/script>/gi, '')
    .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '')
}

export function RichTextView({ html, className = '', emptyText = '暂无内容' }) {
  const clean = sanitizeHtml(html)
  if (!clean || clean === '<br>') return <p className={`text-[13px] text-ink-4 ${className}`}>{emptyText}</p>
  return (
    <div
      className={`pm-rich-text text-[13px] leading-6 text-ink-1 ${className}`}
      dangerouslySetInnerHTML={{ __html: clean }}
    />
  )
}

/** 轻量富文本编辑器：加粗 / 斜体 / 下划线 / 有序 / 无序列表，输出 HTML 字符串 */
export function RichTextEditor({ value, onChange, placeholder = '请输入内容', minHeight = 96 }) {
  const ref = useRef(null)
  useEffect(() => {
    if (ref.current && ref.current.innerHTML !== (value || '')) {
      ref.current.innerHTML = value || ''
    }
    // 只在挂载与外部值整体替换（如切换编辑对象）时同步，避免输入时重置光标
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value === '' ? '' : null])

  const exec = (cmd) => {
    ref.current?.focus()
    document.execCommand(cmd, false, null)
    onChange?.(ref.current?.innerHTML || '')
  }

  const tools = [
    { cmd: 'bold', icon: Bold, tip: '加粗' },
    { cmd: 'italic', icon: Italic, tip: '斜体' },
    { cmd: 'underline', icon: Underline, tip: '下划线' },
    { cmd: 'insertUnorderedList', icon: List, tip: '无序列表' },
    { cmd: 'insertOrderedList', icon: ListOrdered, tip: '有序列表' },
  ]

  return (
    <div className="overflow-hidden rounded-[8px] border border-line-1 bg-surface-card focus-within:border-brand-500 focus-within:shadow-[0_0_0_3px_rgba(31,111,255,0.10)]">
      <div className="flex items-center gap-0.5 border-b border-line-3 bg-surface-subtle px-1.5 py-1">
        {tools.map((t) => (
          <button
            key={t.cmd}
            type="button"
            title={t.tip}
            onMouseDown={(e) => e.preventDefault()}
            onClick={() => exec(t.cmd)}
            className="flex h-7 w-7 items-center justify-center rounded-[6px] text-ink-3 transition-colors hover:bg-surface-hover hover:text-ink-1"
          >
            <t.icon size={14} strokeWidth={1.9} />
          </button>
        ))}
      </div>
      <div
        ref={ref}
        contentEditable
        suppressContentEditableWarning
        data-placeholder={placeholder}
        onInput={(e) => onChange?.(e.currentTarget.innerHTML)}
        onBlur={(e) => onChange?.(e.currentTarget.innerHTML)}
        className="pm-rich-input w-full px-3 py-2 text-[13px] leading-[22px] text-ink-1 outline-none"
        style={{ minHeight }}
      />
    </div>
  )
}

/** 单选 / 多选成员弹窗（用户来自系统用户列表） */
export function MemberPickerModal({ open, onClose, multiple = true, title = '选择成员', selectedIds = [], onConfirm }) {
  const [users, setUsers] = useState([])
  const [keyword, setKeyword] = useState('')
  const [picked, setPicked] = useState([])
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    if (!open) return
    setKeyword('')
    setPicked(selectedIds.map((id) => String(id)))
    setLoading(true)
    userListApi({ pageNum: 1, pageSize: 500 })
      .then((r) => setUsers(Array.isArray(r) ? r : r?.list || []))
      .catch(() => setUsers([]))
      .finally(() => setLoading(false))
  }, [open, selectedIds])

  const filtered = useMemo(() => {
    const kw = keyword.trim().toLowerCase()
    if (!kw) return users
    return users.filter((u) =>
      [u.nickName, u.userName, u.deptName].some((v) => String(v || '').toLowerCase().includes(kw))
    )
  }, [users, keyword])

  const itemOf = (u) => ({ userId: u.userId, name: u.nickName || u.userName })

  const toggle = (u) => {
    const id = String(u.userId)
    if (multiple) {
      setPicked((p) => (p.includes(id) ? p.filter((x) => x !== id) : [...p, id]))
    } else {
      setPicked([id])
    }
  }

  const confirm = () => {
    const map = new Map(users.map((u) => [String(u.userId), itemOf(u)]))
    // 已选但不在当前第一页用户里的（历史数据）保留名称由调用方兜底
    const result = picked.map((id) => map.get(id) || { userId: id, name: id })
    onConfirm?.(result)
    onClose?.()
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      width={520}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button onClick={confirm} disabled={!picked.length}>
            确定{picked.length ? `(${picked.length})` : ''}
          </Button>
        </>
      }
    >
      <SearchInput value={keyword} onChange={setKeyword} placeholder="搜索姓名、账号或部门" className="mb-3" />
      <div className="max-h-[360px] overflow-y-auto rounded-[8px] border border-line-3">
        {loading && <p className="px-3 py-6 text-center text-xs text-ink-4">加载中…</p>}
        {!loading && filtered.length === 0 && <p className="px-3 py-6 text-center text-xs text-ink-4">没有匹配的成员</p>}
        {!loading &&
          filtered.map((u) => {
            const id = String(u.userId)
            const checked = picked.includes(id)
            return (
              <button
                key={id}
                type="button"
                onClick={() => toggle(u)}
                className={`flex w-full items-center gap-3 border-b border-line-3 px-3 py-2.5 text-left last:border-b-0 ${
                  checked ? 'bg-brand-50' : 'hover:bg-surface-hover'
                }`}
              >
                <Checkbox checked={checked} onChange={() => toggle(u)} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-[13px] text-ink-1">{u.nickName || u.userName}</span>
                  <span className="block truncate text-2xs text-ink-4">
                    {u.userName}
                    {u.deptName ? ` · ${u.deptName}` : ''}
                  </span>
                </span>
              </button>
            )
          })}
      </div>
    </Modal>
  )
}

/** 角色选择弹窗 */
export function RolePickerModal({ open, onClose, onConfirm }) {
  const [roles, setRoles] = useState([])
  const [picked, setPicked] = useState([])
  useEffect(() => {
    if (!open) return
    setPicked([])
    roleOptionApi()
      .then((r) => setRoles(Array.isArray(r) ? r : r?.list || []))
      .catch(() => setRoles([]))
  }, [open])
  const toggle = (id) => setPicked((p) => (p.includes(id) ? p.filter((x) => x !== id) : [...p, id]))
  return (
    <Modal
      open={open}
      onClose={onClose}
      title="选择角色"
      width={440}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button
            disabled={!picked.length}
            onClick={() => {
              const items = roles
                .filter((r) => picked.includes(String(r.roleId)))
                .map((r) => ({ subjectType: 'ROLE', subjectId: String(r.roleId), subjectName: r.roleName }))
              onConfirm?.(items)
              onClose?.()
            }}
          >
            确定{picked.length ? `(${picked.length})` : ''}
          </Button>
        </>
      }
    >
      <div className="max-h-[320px] overflow-y-auto rounded-[8px] border border-line-3">
        {roles.length === 0 && <p className="px-3 py-6 text-center text-xs text-ink-4">暂无可选角色</p>}
        {roles.map((r) => {
          const id = String(r.roleId)
          return (
            <button
              key={id}
              type="button"
              onClick={() => toggle(id)}
              className={`flex w-full items-center gap-3 border-b border-line-3 px-3 py-2.5 text-left last:border-b-0 ${
                picked.includes(id) ? 'bg-brand-50' : 'hover:bg-surface-hover'
              }`}
            >
              <Checkbox checked={picked.includes(id)} onChange={() => toggle(id)} />
              <span className="text-[13px] text-ink-1">{r.roleName}</span>
            </button>
          )
        })}
      </div>
    </Modal>
  )
}

/** 权限授权对象列表：角色 + 成员，支持删除与添加 */
export function SubjectEditor({ items = [], onChange, allowRole = true }) {
  const [memberOpen, setMemberOpen] = useState(false)
  const [roleOpen, setRoleOpen] = useState(false)
  const add = (next) => {
    const merged = [...items]
    next.forEach((n) => {
      if (!merged.some((m) => m.subjectType === n.subjectType && m.subjectId === n.subjectId)) merged.push(n)
    })
    onChange?.(merged)
  }
  return (
    <div>
      <div className="flex flex-wrap items-center gap-1.5">
        {items.length === 0 && <span className="text-xs text-ink-4">暂未授权任何成员或角色</span>}
        {items.map((it) => (
          <span
            key={`${it.subjectType}-${it.subjectId}`}
            className="inline-flex h-7 items-center gap-1 rounded-[6px] border border-line-1 bg-surface-subtle px-2 text-xs text-ink-2"
          >
            <span className="text-ink-4">{it.subjectType === 'ROLE' ? '角色' : '成员'}</span>
            {it.subjectName || it.subjectId}
            <button
              type="button"
              className="ml-0.5 text-ink-4 hover:text-danger"
              onClick={() => onChange?.(items.filter((x) => x !== it))}
              aria-label="移除"
            >
              ×
            </button>
          </span>
        ))}
      </div>
      <div className="mt-2.5 flex items-center gap-2">
        <Button
          size="sm"
          variant="default"
          onClick={() =>
            setMemberOpen(true)
          }
        >
          添加成员
        </Button>
        {allowRole && (
          <Button size="sm" variant="default" onClick={() => setRoleOpen(true)}>
            添加角色
          </Button>
        )}
      </div>
      <MemberPickerModal
        open={memberOpen}
        onClose={() => setMemberOpen(false)}
        selectedIds={items.filter((i) => i.subjectType === 'USER').map((i) => i.subjectId)}
        onConfirm={(list) => add(list.map((u) => ({ subjectType: 'USER', subjectId: String(u.userId), subjectName: u.name })))}
      />
      <RolePickerModal open={roleOpen} onClose={() => setRoleOpen(false)} onConfirm={add} />
    </div>
  )
}

/** 关联工作项 / 缺陷选择器（数据源 = 项目管理工作项） */
export function WorkItemPickerModal({
  open,
  onClose,
  title = '选择工作项',
  projectId: defaultProjectId = '',
  fixedType = '',
  selected = [],
  onConfirm,
}) {
  const [projects, setProjects] = useState([])
  const [pid, setPid] = useState('')
  const [type, setType] = useState('')
  const [keyword, setKeyword] = useState('')
  const [kw, setKw] = useState('')
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [picked, setPicked] = useState({})

  useEffect(() => {
    if (!open) return
    setPicked(Object.fromEntries((selected || []).map((s) => [String(s.workItemId), s])))
    setKeyword('')
    setKw('')
    setType(fixedType || '')
    projectAllApi()
      .then((r) => {
        const list = (r?.data || r || []).filter((p) => p.projectId || p.id)
        const mapped = list.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name }))
        setProjects(mapped)
        const first = mapped.find((p) => String(p.projectId) === String(defaultProjectId)) || mapped[0]
        setPid(first ? String(first.projectId) : '')
      })
      .catch(() => setProjects([]))
  }, [open, defaultProjectId, fixedType, selected])

  useEffect(() => {
    const timer = window.setTimeout(() => setKw(keyword.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [keyword])

  useEffect(() => {
    if (!open || !pid) return undefined
    let alive = true
    setLoading(true)
    taskListApi({
      projectId: pid,
      workItemType: type || undefined,
      keyword: kw || undefined,
      view: 'all',
      pageNum: 1,
      pageSize: 100,
    })
      .then((r) => {
        if (alive) setRows(r?.list || [])
      })
      .catch(() => {
        if (alive) setRows([])
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [open, pid, type, kw])

  const toggle = (row) => {
    const summary = {
      workItemId: row.taskId || row.id,
      identifier: row.identifier,
      taskName: row.taskName,
      workItemType: row.workItemType,
      workItemTypeName: row.workItemTypeName,
      taskPriority: row.taskPriority,
      priorityName: workItemPriorityName(row.taskPriority),
      status: row.status,
      statusName: WORK_ITEM_STATUS[row.status] || row.statusName || '未开始',
      projectId: row.projectId || pid,
    }
    setPicked((p) => {
      const next = { ...p }
      const key = String(summary.workItemId)
      if (next[key]) delete next[key]
      else next[key] = summary
      return next
    })
  }

  const pickedList = Object.values(picked)

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      width={720}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button disabled={!pickedList.length} onClick={() => { onConfirm?.(pickedList); onClose?.() }}>
            确定{pickedList.length ? `(${pickedList.length})` : ''}
          </Button>
        </>
      }
    >
      <div className="mb-3 flex items-center gap-2">
        <Select
          className="w-[200px]"
          value={pid}
          onChange={(v) => setPid(v || '')}
          options={projects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
          placeholder="选择项目"
          clearable={false}
        />
        {!fixedType && (
          <Select
            className="w-[120px]"
            value={type}
            onChange={(v) => setType(v || '')}
            options={[{ label: '全部类型', value: '' }, ...WORK_ITEM_TYPE_OPTIONS]}
            placeholder="全部类型"
            clearable={false}
          />
        )}
        {fixedType && <Tag tone="danger">仅缺陷</Tag>}
        <SearchInput value={keyword} onChange={setKeyword} placeholder="搜索编号或名称" className="min-w-0 flex-1" />
      </div>
      <div className="max-h-[380px] overflow-y-auto rounded-[8px] border border-line-3">
        {loading && <p className="px-3 py-8 text-center text-xs text-ink-4">加载中…</p>}
        {!loading && !pid && <p className="px-3 py-8 text-center text-xs text-ink-4">请先选择项目</p>}
        {!loading && pid && rows.length === 0 && <p className="px-3 py-8 text-center text-xs text-ink-4">该项目下没有符合条件的工作项</p>}
        {!loading &&
          rows.map((r) => {
            const key = String(r.taskId || r.id)
            const checked = !!picked[key]
            const t = WORK_ITEM_TYPE[r.workItemType] || WORK_ITEM_TYPE.TASK
            return (
              <button
                key={key}
                type="button"
                onClick={() => toggle(r)}
                className={`flex w-full items-center gap-3 border-b border-line-3 px-3 py-2.5 text-left last:border-b-0 ${
                  checked ? 'bg-brand-50' : 'hover:bg-surface-hover'
                }`}
              >
                <Checkbox checked={checked} onChange={() => toggle(r)} />
                <span className="w-[76px] shrink-0 text-xs tabular-nums text-ink-3">{r.identifier || '—'}</span>
                <span className="min-w-0 flex-1 truncate text-[13px] text-ink-1">{r.taskName}</span>
                <Tag tone={t.tone}>{t.label}</Tag>
                <span className="w-[52px] shrink-0 text-xs text-ink-3">{WORK_ITEM_STATUS[r.status] || r.statusName || '—'}</span>
                <span className="w-[44px] shrink-0 text-xs text-ink-4">优先级 {workItemPriorityName(r.taskPriority)}</span>
              </button>
            )
          })}
      </div>
    </Modal>
  )
}

/** 新建 / 编辑测试计划弹窗 */
export function PlanFormModal({ open, onClose, plan, defaultProjectId = '', onSaved }) {
  const [form, setForm] = useState({ name: '', owners: [], stage: 'SYSTEM', projectId: '', startDate: '', endDate: '', remark: '' })
  const [projects, setProjects] = useState([])
  const [ownerOpen, setOwnerOpen] = useState(false)
  const [saving, setSaving] = useState(false)
  const [stageOptions, setStageOptions] = useState(STAGE_OPTIONS)
  const [planProperties, setPlanProperties] = useState([])
  const [propertyValues, setPropertyValues] = useState({})

  useEffect(() => {
    if (!open) return
    setForm({
      name: plan?.name || '',
      owners: plan
        ? (plan.ownerIds || []).map((id, i) => ({
            userId: id,
            name: (plan.ownerNames || '').split('、')[i] || String(id),
          }))
        : [],
      stage: plan?.stage || 'SYSTEM',
      projectId: plan?.projectId || defaultProjectId || '',
      startDate: plan?.startDate ? String(plan.startDate).slice(0, 10) : '',
      endDate: plan?.endDate ? String(plan.endDate).slice(0, 10) : '',
      remark: plan?.remark || '',
    })
    setPropertyValues(plan?.propertyValues || {})
    testPlanPropertyConfigApi()
      .then((r) => {
        const opts = (r?.stageOptions || []).filter((o) => o?.value && o?.label)
        setStageOptions(opts.length ? opts : STAGE_OPTIONS)
        setPlanProperties((r?.properties || []).filter((p) => p.enabled !== false))
        if (!plan?.stage && opts.length) setForm((f) => ({ ...f, stage: opts[0].value }))
      })
      .catch(() => {
        setStageOptions(STAGE_OPTIONS)
        setPlanProperties([])
      })
    projectAllApi()
      .then((r) => {
        const list = (r?.data || r || []).filter((p) => p.projectId || p.id)
        setProjects(list.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name })))
      })
      .catch(() => setProjects([]))
  }, [open, plan, defaultProjectId])

  const save = async () => {
    if (!form.name.trim()) return toast.warning('请填写测试计划名称')
    if (!form.owners.length) return toast.warning('请选择测试计划负责人')
    if (!form.projectId) return toast.warning('请选择关联项目')
    const missingProp = planProperties.find((p) => p.required && !String(propertyValues[p.id] || '').trim())
    if (missingProp) return toast.warning(`请填写计划属性「${missingProp.name}」`)
    setSaving(true)
    try {
      const id = await testPlanSaveApi({
        id: plan?.id || undefined,
        projectId: String(form.projectId),
        name: form.name.trim(),
        ownerIds: form.owners.map((o) => (Number.isNaN(Number(o.userId)) ? o.userId : Number(o.userId))),
        ownerNames: form.owners.map((o) => o.name),
        stage: form.stage,
        startDate: form.startDate || undefined,
        endDate: form.endDate || undefined,
        remark: form.remark || '',
        propertyValues: planProperties.reduce((acc, p) => {
          acc[p.id] = String(propertyValues[p.id] ?? '').trim()
          return acc
        }, {}),
      })
      toast.success(plan?.id ? '测试计划已更新' : '测试计划已创建')
      onSaved?.(id || plan?.id)
      onClose?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={plan?.id ? '编辑测试计划' : '新建测试计划'}
      width={600}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button loading={saving} onClick={save}>
            确定
          </Button>
        </>
      }
    >
      <Field label="测试计划名称" required labelWidth={112}>
        <Input
          value={form.name}
          maxLength={200}
          onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
          placeholder="例如：登录回归测试"
        />
      </Field>
      <Field label="测试计划负责人" required labelWidth={112}>
        <div className="flex min-h-[38px] flex-wrap items-center gap-1.5 rounded-[8px] border border-line-1 px-2 py-1.5">
          {form.owners.map((o) => (
            <span key={o.userId} className="inline-flex h-6 items-center gap-1 rounded-[6px] bg-surface-subtle px-2 text-xs text-ink-2">
              {o.name}
              <button type="button" className="text-ink-4 hover:text-danger" onClick={() => setForm((f) => ({ ...f, owners: f.owners.filter((x) => x.userId !== o.userId) }))}>
                ×
              </button>
            </span>
          ))}
          <button type="button" className="text-xs text-brand-500 hover:text-brand-600" onClick={() => setOwnerOpen(true)}>
            + 选择成员
          </button>
        </div>
      </Field>
      <Field label="测试阶段" required labelWidth={112}>
        <Select
          value={form.stage}
          onChange={(v) => setForm((f) => ({ ...f, stage: v || stageOptions[0]?.value || 'SYSTEM' }))}
          options={stageOptions.some((o) => o.value === form.stage) ? stageOptions : [...stageOptions, { value: form.stage, label: form.stage }]}
          clearable={false}
        />
      </Field>
      {planProperties.map((prop) => (
        <Field key={prop.id} label={prop.name} required={prop.required} labelWidth={112}>
          {prop.propType === 'SELECT' ? (
            <Select
              value={propertyValues[prop.id] || ''}
              onChange={(v) => setPropertyValues((m) => ({ ...m, [prop.id]: v || '' }))}
              options={(prop.options || []).map((o) => ({ label: o.label, value: o.value }))}
              placeholder={`请选择${prop.name}`}
            />
          ) : (
            <Input
              value={propertyValues[prop.id] || ''}
              maxLength={prop.propType === 'NUMBER' ? 30 : 200}
              onChange={(e) => setPropertyValues((m) => ({ ...m, [prop.id]: e.target.value }))}
              placeholder={prop.propType === 'NUMBER' ? '请输入数字' : `请输入${prop.name}`}
            />
          )}
        </Field>
      ))}
      <Field label="关联项目" required labelWidth={112}>
        <Select
          value={String(form.projectId)}
          onChange={(v) => setForm((f) => ({ ...f, projectId: v || '' }))}
          options={projects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
          placeholder="选择项目"
          clearable={false}
          disabled={!!plan?.id}
        />
      </Field>
      <div className="flex gap-3">
        <Field label="开始日期" labelWidth={112} className="flex-1">
          <Input type="date" value={form.startDate} onChange={(e) => setForm((f) => ({ ...f, startDate: e.target.value }))} />
        </Field>
        <Field label="结束日期" labelWidth={84} className="flex-1">
          <Input type="date" value={form.endDate} onChange={(e) => setForm((f) => ({ ...f, endDate: e.target.value }))} />
        </Field>
      </div>
      <Field label="备注" labelWidth={112}>
        <Textarea rows={2} value={form.remark} onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))} placeholder="补充说明（可选）" />
      </Field>
      <p className="pl-[124px] text-2xs leading-5 text-ink-4">
        默认权限：计划负责人、项目成员及「权限配置」中授权的成员可查看和编辑该计划。
      </p>
      <MemberPickerModal
        open={ownerOpen}
        onClose={() => setOwnerOpen(false)}
        title="选择测试计划负责人"
        selectedIds={form.owners.map((o) => o.userId)}
        onConfirm={(list) => setForm((f) => ({ ...f, owners: list }))}
      />
    </Modal>
  )
}

/** 新建 / 编辑用例库弹窗 */
export function LibraryFormModal({ open, onClose, library, configs = [], onSaved }) {
  const [form, setForm] = useState({ name: '', propertyConfigId: 'cfg_default' })
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm({ name: library?.name || '', propertyConfigId: library?.propertyConfigId || 'cfg_default' })
  }, [open, library])

  const save = async () => {
    if (!form.name.trim()) return toast.warning('请填写用例库名称')
    setSaving(true)
    try {
      const id = await testLibrarySaveApi({
        id: library?.id || undefined,
        name: form.name.trim(),
        propertyConfigId: form.propertyConfigId || 'cfg_default',
      })
      toast.success(library?.id ? '用例库已更新' : '用例库已创建')
      onSaved?.(id || library?.id)
      onClose?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={library?.id ? '编辑用例库' : '新建用例库'}
      width={460}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button loading={saving} onClick={save}>
            确定
          </Button>
        </>
      }
    >
      <Field label="用例库名称" required labelWidth={100}>
        <Input
          value={form.name}
          maxLength={120}
          onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
          placeholder="例如：核心回归用例库"
        />
      </Field>
      <Field label="用例属性配置" required labelWidth={100}>
        <Select
          value={form.propertyConfigId}
          onChange={(v) => setForm((f) => ({ ...f, propertyConfigId: v || 'cfg_default' }))}
          options={configs.map((c) => ({ label: c.name, value: c.id }))}
          placeholder="默认配置"
          clearable={false}
        />
      </Field>
      <p className="pl-[112px] text-2xs leading-5 text-ink-4">用例库为团队共享，所有成员默认可见，写操作权限可在用例库设置中配置。</p>
    </Modal>
  )
}