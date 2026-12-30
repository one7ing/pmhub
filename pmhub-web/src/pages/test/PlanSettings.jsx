import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ArrowDown, ArrowUp, Plus, Trash2 } from 'lucide-react'
import {
  Button,
  Checkbox,
  ConfirmModal,
  Field,
  Input,
  Page,
  Select,
  Tabs,
  Tag,
  Textarea,
  toast,
} from '@/ui'
import {
  testPlanConfigGetApi,
  testPlanConfigSaveApi,
  testPlanDeleteApi,
  testPlanDetailApi,
  testPlanPermissionListApi,
  testPlanPermissionSaveApi,
  testPlanPropertyConfigApi,
  testPlanPropertyConfigSaveApi,
  testPlanSaveApi,
} from '@/api/test'
import { projectAllApi } from '@/api/project'
import { MemberPickerModal, SubjectEditor } from './components'
import {
  EXEC_RESULT_ACTIONS,
  MATRIX_ROWS,
  PLAN_PROP_TYPE_OPTIONS,
  RESULT,
  STAGE_OPTIONS,
  fmtDate,
  invalidateStageOptionsCache,
} from './shared.jsx'

const TABS = [
  { key: 'info', label: '测试计划信息' },
  { key: 'property', label: '计划属性' },
  { key: 'config', label: '执行配置' },
  { key: 'permission', label: '权限配置' },
  { key: 'danger', label: '更多' },
]

const SOURCE_LABEL = {
  PLAN: '当前使用：本计划单独配置的执行要求',
  PROJECT: '当前使用：继承项目默认执行配置',
  SYSTEM: '当前使用：系统默认执行配置',
}

const STAGE_CODE_RE = /^[A-Za-z0-9_-]+$/

const emptyCustomProp = () => ({
  id: '',
  name: '',
  propType: 'TEXT',
  options: [],
  required: false,
  enabled: true,
})

/** 计划设置：计划信息 / 计划属性 / 执行配置矩阵 / 权限配置 / 删除 */
export default function PlanSettings() {
  const { planId, tab = 'info' } = useParams()
  const navigate = useNavigate()
  const activeTab = TABS.some((t) => t.key === tab) ? tab : 'info'

  const [plan, setPlan] = useState(null)
  const [form, setForm] = useState({ name: '', owners: [], stage: 'SYSTEM', projectId: '', startDate: '', endDate: '', remark: '' })
  const [propertyValues, setPropertyValues] = useState({})
  const [projects, setProjects] = useState([])
  const [ownerOpen, setOwnerOpen] = useState(false)
  const [savingInfo, setSavingInfo] = useState(false)

  const [propConfig, setPropConfig] = useState({ stageOptions: STAGE_OPTIONS, properties: [], canManage: false })
  const [stageDraft, setStageDraft] = useState([])
  const [customDraft, setCustomDraft] = useState([])
  const [savingProps, setSavingProps] = useState(false)

  const [config, setConfig] = useState({ matrix: {}, source: 'SYSTEM', projectDefault: null })
  const [matrix, setMatrix] = useState({})
  const [applyDefault, setApplyDefault] = useState(false)
  const [savingConfig, setSavingConfig] = useState(false)

  const [permItems, setPermItems] = useState([])
  const [savingPerm, setSavingPerm] = useState(false)

  const [deleteOpen, setDeleteOpen] = useState(false)

  const loadPlan = useCallback(() => {
    if (!planId) return
    testPlanDetailApi(planId)
      .then((r) => {
        const p = r?.plan || {}
        setPlan(p)
        setForm({
          name: p.name || '',
          owners: (p.ownerIds || []).map((id, i) => ({
            userId: id,
            name: (p.ownerNames || '').split('、')[i] || String(id),
          })),
          stage: p.stage || 'SYSTEM',
          projectId: p.projectId || '',
          startDate: fmtDate(p.startDate),
          endDate: fmtDate(p.endDate),
          remark: p.remark || '',
        })
        setPropertyValues(r?.propertyValues || {})
      })
      .catch(() => setPlan(null))
  }, [planId])

  const loadPropertyConfig = useCallback(() => {
    testPlanPropertyConfigApi()
      .then((r) => {
        const cfg = {
          stageOptions: (r?.stageOptions || []).length ? r.stageOptions : STAGE_OPTIONS,
          properties: r?.properties || [],
          canManage: !!r?.canManage,
        }
        setPropConfig(cfg)
        setStageDraft(cfg.stageOptions.map((o) => ({ value: o.value, label: o.label })))
        setCustomDraft(
          cfg.properties.map((p) => ({
            id: p.id,
            name: p.name || '',
            propType: p.propType || 'TEXT',
            options: (p.options || []).map((o) => ({ value: o.value, label: o.label })),
            required: !!p.required,
            enabled: p.enabled !== false,
          })),
        )
      })
      .catch(() => {})
  }, [])

  const loadConfig = useCallback(() => {
    if (!planId) return
    testPlanConfigGetApi(planId)
      .then((r) => {
        const m = r?.matrix || {}
        setConfig({ matrix: m, source: r?.source || 'SYSTEM', projectDefault: r?.projectDefault || null })
        setMatrix(JSON.parse(JSON.stringify(m)))
      })
      .catch(() => {})
  }, [planId])

  const loadPermissions = useCallback(() => {
    if (!planId) return
    testPlanPermissionListApi(planId)
      .then((r) => setPermItems(Array.isArray(r) ? r : []))
      .catch(() => setPermItems([]))
  }, [planId])

  useEffect(() => {
    loadPlan()
    loadConfig()
    loadPropertyConfig()
    projectAllApi()
      .then((r) => {
        const list = (r?.data || r || []).filter((p) => p.projectId || p.id)
        setProjects(list.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name })))
      })
      .catch(() => setProjects([]))
  }, [loadPlan, loadConfig, loadPropertyConfig])

  useEffect(() => {
    if (activeTab === 'permission') loadPermissions()
  }, [activeTab, loadPermissions])

  const saveInfo = async () => {
    if (!form.name.trim()) return toast.warning('请填写测试计划名称')
    if (!form.owners.length) return toast.warning('请选择测试计划负责人')
    const activeProps = propConfig.properties.filter((p) => p.enabled !== false)
    const missingProp = activeProps.find((p) => p.required && !String(propertyValues[p.id] || '').trim())
    if (missingProp) return toast.warning(`请填写计划属性「${missingProp.name}」`)
    setSavingInfo(true)
    try {
      await testPlanSaveApi({
        id: planId,
        projectId: form.projectId,
        name: form.name.trim(),
        ownerIds: form.owners.map((o) => (Number.isNaN(Number(o.userId)) ? o.userId : Number(o.userId))),
        ownerNames: form.owners.map((o) => o.name),
        stage: form.stage,
        startDate: form.startDate || undefined,
        endDate: form.endDate || undefined,
        remark: form.remark || '',
        propertyValues: activeProps.reduce((acc, p) => {
          acc[p.id] = String(propertyValues[p.id] ?? '').trim()
          return acc
        }, {}),
      })
      toast.success('测试计划信息已更新')
      loadPlan()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingInfo(false)
    }
  }

  // ---------------------------- 计划属性配置 ----------------------------

  const updateStageDraft = (index, patch) => {
    setStageDraft((list) => list.map((o, i) => (i === index ? { ...o, ...patch } : o)))
  }

  const moveStageDraft = (index, delta) => {
    const target = index + delta
    if (target < 0 || target >= stageDraft.length) return
    setStageDraft((list) => {
      const next = [...list]
      ;[next[index], next[target]] = [next[target], next[index]]
      return next
    })
  }

  const removeStageDraft = (index) => {
    if (stageDraft.length <= 1) return toast.warning('测试阶段至少保留一个选项')
    setStageDraft((list) => list.filter((_, i) => i !== index))
  }

  const addStageDraft = () => {
    if (stageDraft.length >= 20) return toast.warning('测试阶段选项最多 20 项')
    setStageDraft((list) => [...list, { value: '', label: '' }])
  }

  const updateCustomDraft = (index, patch) => {
    setCustomDraft((list) => list.map((p, i) => (i === index ? { ...p, ...patch } : p)))
  }

  const moveCustomDraft = (index, delta) => {
    const target = index + delta
    if (target < 0 || target >= customDraft.length) return
    setCustomDraft((list) => {
      const next = [...list]
      ;[next[index], next[target]] = [next[target], next[index]]
      return next
    })
  }

  const addCustomOption = (index) => {
    setCustomDraft((list) =>
      list.map((p, i) => (i === index ? { ...p, options: [...(p.options || []), { value: '', label: '' }] } : p)),
    )
  }

  const updateCustomOption = (propIndex, optionIndex, patch) => {
    setCustomDraft((list) =>
      list.map((p, i) =>
        i === propIndex
          ? { ...p, options: (p.options || []).map((o, j) => (j === optionIndex ? { ...o, ...patch } : o)) }
          : p,
      ),
    )
  }

  const removeCustomOption = (propIndex, optionIndex) => {
    setCustomDraft((list) =>
      list.map((p, i) => (i === propIndex ? { ...p, options: (p.options || []).filter((_, j) => j !== optionIndex) } : p)),
    )
  }

  const saveProperties = async () => {
    if (!propConfig.canManage) return toast.warning('仅管理员可修改计划属性配置')
    // 测试阶段选项前端先做基础校验，后端会再做一次完整校验
    const stageValues = new Set()
    const stageLabels = new Set()
    for (let i = 0; i < stageDraft.length; i += 1) {
      const value = String(stageDraft[i].value || '').trim()
      const label = String(stageDraft[i].label || '').trim()
      if (!value || !label) return toast.warning(`第 ${i + 1} 个测试阶段选项的编码和名称不能为空`)
      if (!STAGE_CODE_RE.test(value)) return toast.warning(`第 ${i + 1} 个测试阶段选项编码仅支持字母、数字、下划线和短横线`)
      if (stageValues.has(value)) return toast.warning(`测试阶段选项编码不能重复：${value}`)
      if (stageLabels.has(label)) return toast.warning(`测试阶段选项名称不能重复：${label}`)
      stageValues.add(value)
      stageLabels.add(label)
    }
    const names = new Set()
    const properties = []
    for (let i = 0; i < customDraft.length; i += 1) {
      const p = customDraft[i]
      const name = String(p.name || '').trim()
      if (!name) return toast.warning(`第 ${i + 1} 个自定义属性名称不能为空`)
      if (names.has(name)) return toast.warning(`自定义属性名称不能重复：${name}`)
      names.add(name)
      let options = []
      if (p.propType === 'SELECT') {
        if (!p.options?.length) return toast.warning(`自定义属性「${name}」至少需要 1 个选项`)
        const optValues = new Set()
        const optLabels = new Set()
        for (let j = 0; j < p.options.length; j += 1) {
          const value = String(p.options[j].value || '').trim()
          const label = String(p.options[j].label || '').trim()
          if (!value || !label) return toast.warning(`自定义属性「${name}」第 ${j + 1} 个选项的编码和名称不能为空`)
          if (optValues.has(value)) return toast.warning(`自定义属性「${name}」的选项编码不能重复：${value}`)
          if (optLabels.has(label)) return toast.warning(`自定义属性「${name}」的选项名称不能重复：${label}`)
          optValues.add(value)
          optLabels.add(label)
          options.push({ value, label })
        }
      }
      properties.push({
        id: p.id || undefined,
        name,
        propType: p.propType,
        options,
        required: !!p.required && p.enabled !== false,
        enabled: p.enabled !== false,
      })
    }
    setSavingProps(true)
    try {
      const r = await testPlanPropertyConfigSaveApi({
        stageOptions: stageDraft.map((o) => ({ value: String(o.value || '').trim(), label: String(o.label || '').trim() })),
        properties,
      })
      const cfg = {
        stageOptions: (r?.stageOptions || []).length ? r.stageOptions : STAGE_OPTIONS,
        properties: r?.properties || [],
        canManage: r?.canManage !== false,
      }
      setPropConfig(cfg)
      setStageDraft(cfg.stageOptions.map((o) => ({ value: o.value, label: o.label })))
      setCustomDraft(
        cfg.properties.map((p) => ({
          id: p.id,
          name: p.name || '',
          propType: p.propType || 'TEXT',
          options: (p.options || []).map((o) => ({ value: o.value, label: o.label })),
          required: !!p.required,
          enabled: p.enabled !== false,
        })),
      )
      invalidateStageOptionsCache()
      toast.success('计划属性已保存')
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingProps(false)
    }
  }

  const toggleMatrix = (resultKey, flag, checked) => {
    setMatrix((m) => ({
      ...m,
      [resultKey]: { ...(m[resultKey] || {}), [flag]: checked },
    }))
  }

  const saveConfig = async () => {
    setSavingConfig(true)
    try {
      await testPlanConfigSaveApi({
        scope: 'PLAN',
        planId,
        matrix,
        applyToProjectDefault: applyDefault,
      })
      toast.success(applyDefault ? '执行配置已保存，并更新为项目默认配置' : '执行配置已保存')
      setApplyDefault(false)
      loadConfig()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingConfig(false)
    }
  }

  const savePermissions = async () => {
    setSavingPerm(true)
    try {
      await testPlanPermissionSaveApi({
        planId,
        items: permItems.map((i) => ({ subjectType: i.subjectType, subjectId: i.subjectId, subjectName: i.subjectName })),
      })
      toast.success('权限配置已保存')
      loadPermissions()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingPerm(false)
    }
  }

  const deletePlan = async () => {
    try {
      await testPlanDeleteApi(planId)
      toast.success('测试计划已删除')
      setDeleteOpen(false)
      navigate('/test/plans')
    } catch {
      /* 请求层已提示 */
    }
  }

  const stageSelectOptions = propConfig.stageOptions.some((o) => o.value === form.stage)
    ? propConfig.stageOptions
    : [...propConfig.stageOptions, { value: form.stage, label: form.stage }]
  const activeCustomProps = propConfig.properties.filter((p) => p.enabled !== false)

  return (
    <Page>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2">
          <button type="button" className="text-[13px] text-ink-3 hover:text-brand-500" onClick={() => navigate('/test/plans')}>
            测试管理 / 计划
          </button>
          <span className="text-ink-5">/</span>
          <span className="truncate text-[13px] font-medium text-ink-1">{plan?.name || '测试计划'}</span>
          <span className="text-ink-5">/</span>
          <span className="text-[13px] text-ink-3">测试计划设置</span>
        </div>
        <Tabs
          bordered={false}
          value="setting"
          onChange={(k) => k === 'case' && navigate(`/test/plans/${planId}`)}
          items={[
            { key: 'case', label: '用例' },
            { key: 'setting', label: '测试计划设置' },
          ]}
        />
      </div>

      <Tabs items={TABS} value={activeTab} onChange={(k) => navigate(`/test/plans/${planId}/settings/${k}`)} />

      {activeTab === 'info' && (
        <div className="max-w-[680px] rounded-[6px] border border-line-1 bg-surface-card p-6">
          <Field label="测试计划名称" required labelWidth={118}>
            <Input
              value={form.name}
              maxLength={200}
              onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
              placeholder="例如：登录回归测试"
            />
          </Field>
          <Field label="测试计划负责人" required labelWidth={118}>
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
          <Field label="测试阶段" required labelWidth={118}>
            <Select
              value={form.stage}
              onChange={(v) => setForm((f) => ({ ...f, stage: v || stageSelectOptions[0]?.value || 'SYSTEM' }))}
              options={stageSelectOptions}
              clearable={false}
            />
          </Field>
          {activeCustomProps.map((prop) => (
            <Field key={prop.id} label={prop.name} required={prop.required} labelWidth={118}>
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
          <Field label="关联项目" labelWidth={118}>
            <Select
              value={String(form.projectId)}
              onChange={(v) => setForm((f) => ({ ...f, projectId: v || '' }))}
              options={projects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
              disabled
              clearable={false}
            />
          </Field>
          <div className="flex gap-3">
            <Field label="开始日期" labelWidth={118} className="flex-1">
              <Input type="date" value={form.startDate} onChange={(e) => setForm((f) => ({ ...f, startDate: e.target.value }))} />
            </Field>
            <Field label="结束日期" labelWidth={84} className="flex-1">
              <Input type="date" value={form.endDate} onChange={(e) => setForm((f) => ({ ...f, endDate: e.target.value }))} />
            </Field>
          </div>
          <Field label="备注" labelWidth={118}>
            <Textarea rows={3} value={form.remark} onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))} placeholder="补充说明（可选）" />
          </Field>
          <div className="pl-[130px]">
            <Button loading={savingInfo} onClick={saveInfo}>
              更新信息
            </Button>
          </div>
          <MemberPickerModal
            open={ownerOpen}
            onClose={() => setOwnerOpen(false)}
            title="选择测试计划负责人"
            selectedIds={form.owners.map((o) => o.userId)}
            onConfirm={(list) => setForm((f) => ({ ...f, owners: list }))}
          />
        </div>
      )}

      {activeTab === 'property' && (
        <div className="max-w-[860px] space-y-4">
          <div className="flex flex-wrap items-center gap-2 rounded-[6px] border border-line-1 bg-surface-card px-5 py-3">
            <p className="text-[13px] text-ink-2">计划属性对全部测试计划生效：测试阶段选项、自定义属性均可在此维护。</p>
            {!propConfig.canManage && <Tag tone="warning">仅管理员可编辑</Tag>}
          </div>

          <div className="rounded-[6px] border border-line-1 bg-surface-card p-6">
            <div className="mb-1 flex items-center justify-between">
              <p className="text-[14px] font-semibold text-ink-1">测试阶段选项</p>
              <span className="text-xs text-ink-4">新建和编辑测试计划时可选，至少保留 1 项</span>
            </div>
            <div className="mt-3 space-y-2">
              {stageDraft.map((opt, index) => (
                <div key={index} className="flex flex-wrap items-center gap-2">
                  <span className="w-6 text-xs tabular-nums text-ink-4">{index + 1}</span>
                  <Input
                    value={opt.value}
                    disabled={!propConfig.canManage}
                    maxLength={40}
                    onChange={(e) => updateStageDraft(index, { value: e.target.value })}
                    placeholder="阶段编码，如 SMOKE"
                    className="w-[180px]"
                  />
                  <Input
                    value={opt.label}
                    disabled={!propConfig.canManage}
                    maxLength={40}
                    onChange={(e) => updateStageDraft(index, { label: e.target.value })}
                    placeholder="显示名称，如 冒烟测试"
                    className="min-w-[160px] flex-1"
                  />
                  <Button size="xs" variant="ghost" icon={ArrowUp} disabled={!propConfig.canManage || index === 0} onClick={() => moveStageDraft(index, -1)}>
                    上移
                  </Button>
                  <Button size="xs" variant="ghost" icon={ArrowDown} disabled={!propConfig.canManage || index === stageDraft.length - 1} onClick={() => moveStageDraft(index, 1)}>
                    下移
                  </Button>
                  <Button size="xs" variant="ghost" icon={Trash2} disabled={!propConfig.canManage} onClick={() => removeStageDraft(index)}>
                    删除
                  </Button>
                </div>
              ))}
            </div>
            <div className="mt-3">
              <Button size="sm" variant="default" icon={Plus} disabled={!propConfig.canManage} onClick={addStageDraft}>
                添加阶段选项
              </Button>
            </div>
          </div>

          <div className="rounded-[6px] border border-line-1 bg-surface-card p-6">
            <div className="mb-1 flex items-center justify-between">
              <p className="text-[14px] font-semibold text-ink-1">自定义属性</p>
              <span className="text-xs text-ink-4">保存计划信息时填写，已保存的属性值不受删除定义影响</span>
            </div>
            {customDraft.length === 0 && (
              <div className="mt-3 rounded-[8px] border border-dashed border-line-2 py-8 text-center text-xs text-ink-4">
                还没有自定义属性，点击下方按钮新建
              </div>
            )}
            <div className="mt-3 space-y-3">
              {customDraft.map((prop, index) => (
                <div key={prop.id || `new-${index}`} className="rounded-[8px] border border-line-1 p-4">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="w-6 text-xs tabular-nums text-ink-4">{index + 1}</span>
                    <Input
                      value={prop.name}
                      disabled={!propConfig.canManage}
                      maxLength={30}
                      onChange={(e) => updateCustomDraft(index, { name: e.target.value })}
                      placeholder="属性名称，如 测试环境"
                      className="w-[200px]"
                    />
                    <Select
                      className="w-[140px]"
                      value={prop.propType}
                      onChange={(v) => updateCustomDraft(index, { propType: v || 'TEXT', options: v === 'SELECT' ? prop.options || [] : [] })}
                      options={PLAN_PROP_TYPE_OPTIONS}
                      disabled={!propConfig.canManage}
                      clearable={false}
                    />
                    <Checkbox
                      checked={!!prop.required}
                      disabled={!propConfig.canManage || prop.enabled === false}
                      onChange={(v) => updateCustomDraft(index, { required: v })}
                      label="必填"
                    />
                    <Checkbox
                      checked={prop.enabled !== false}
                      disabled={!propConfig.canManage}
                      onChange={(v) => updateCustomDraft(index, { enabled: v })}
                      label="启用"
                    />
                    <div className="ml-auto flex items-center gap-1">
                      <Button size="xs" variant="ghost" icon={ArrowUp} disabled={!propConfig.canManage || index === 0} onClick={() => moveCustomDraft(index, -1)}>
                        上移
                      </Button>
                      <Button size="xs" variant="ghost" icon={ArrowDown} disabled={!propConfig.canManage || index === customDraft.length - 1} onClick={() => moveCustomDraft(index, 1)}>
                        下移
                      </Button>
                      <Button size="xs" variant="ghost" icon={Trash2} disabled={!propConfig.canManage} onClick={() => setCustomDraft((list) => list.filter((_, i) => i !== index))}>
                        删除
                      </Button>
                    </div>
                  </div>
                  {prop.propType === 'SELECT' && (
                    <div className="mt-3 rounded-[6px] bg-surface-subtle/60 p-3">
                      <div className="mb-2 flex items-center justify-between">
                        <span className="text-xs font-medium text-ink-3">单选菜单选项</span>
                        <Button size="xs" variant="ghost" icon={Plus} disabled={!propConfig.canManage} onClick={() => addCustomOption(index)}>
                          添加选项
                        </Button>
                      </div>
                      <div className="space-y-2">
                        {(prop.options || []).map((opt, optIndex) => (
                          <div key={optIndex} className="flex flex-wrap items-center gap-2">
                            <Input
                              value={opt.value}
                              disabled={!propConfig.canManage}
                              maxLength={40}
                              onChange={(e) => updateCustomOption(index, optIndex, { value: e.target.value })}
                              placeholder="选项编码，如 DEV"
                              className="w-[180px]"
                            />
                            <Input
                              value={opt.label}
                              disabled={!propConfig.canManage}
                              maxLength={40}
                              onChange={(e) => updateCustomOption(index, optIndex, { label: e.target.value })}
                              placeholder="显示名称，如 开发环境"
                              className="min-w-[160px] flex-1"
                            />
                            <Button size="xs" variant="ghost" icon={Trash2} disabled={!propConfig.canManage} onClick={() => removeCustomOption(index, optIndex)}>
                              删除
                            </Button>
                          </div>
                        ))}
                        {(prop.options || []).length === 0 && (
                          <p className="text-xs text-ink-4">还没有选项，至少添加 1 个选项后保存</p>
                        )}
                      </div>
                    </div>
                  )}
                </div>
              ))}
            </div>
            <div className="mt-3">
              <Button
                size="sm"
                variant="default"
                icon={Plus}
                disabled={!propConfig.canManage || customDraft.length >= 30}
                onClick={() => setCustomDraft((list) => [...list, emptyCustomProp()])}
              >
                新建自定义属性
              </Button>
            </div>
            <div className="mt-5">
              <Button loading={savingProps} disabled={!propConfig.canManage} onClick={saveProperties}>
                保存计划属性
              </Button>
            </div>
          </div>
        </div>
      )}

      {activeTab === 'config' && (
        <div className="max-w-[760px] rounded-[6px] border border-line-1 bg-surface-card p-6">
          <div className="mb-4 flex flex-wrap items-center gap-2">
            <p className="text-[13px] text-ink-3">设置执行用例时需要提交的表单属性：勾选某个执行结果下的必填项，保存执行结果时会自动校验。</p>
            <Tag tone={config.source === 'PLAN' ? 'primary' : config.source === 'PROJECT' ? 'info' : 'default'}>
              {SOURCE_LABEL[config.source] || SOURCE_LABEL.SYSTEM}
            </Tag>
          </div>
          <div className="overflow-hidden rounded-[8px] border border-line-1">
            <div className="grid grid-cols-[1fr_repeat(4,96px)] items-center border-b border-line-3 bg-surface-subtle px-4 py-2 text-xs font-medium text-ink-3">
              <span>属性</span>
              {EXEC_RESULT_ACTIONS.map((k) => (
                <span key={k} className="text-center">
                  {RESULT[k].label}
                </span>
              ))}
            </div>
            {MATRIX_ROWS.map((row) => (
              <div key={row.key} className="grid grid-cols-[1fr_repeat(4,96px)] items-center border-b border-line-3 px-4 py-3 last:border-b-0">
                <span className="text-[13px] text-ink-1">{row.label}</span>
                {EXEC_RESULT_ACTIONS.map((k) => {
                  const checked = !!matrix?.[k]?.[row.key]
                  return (
                    <span key={k} className="flex items-center justify-center">
                      <Checkbox
                        checked={checked}
                        onChange={(v) => toggleMatrix(k, row.key, v)}
                        label={checked ? '必填' : ''}
                      />
                    </span>
                  )
                })}
              </div>
            ))}
          </div>
          <div className="mt-4 flex items-center gap-2">
            <Checkbox checked={applyDefault} onChange={setApplyDefault} />
            <span className="text-[13px] text-ink-2">同时更新为项目默认执行配置</span>
            <span className="text-xs text-ink-4">（对之后新建的计划生效，不影响其他计划已有的单独配置）</span>
          </div>
          <div className="mt-5">
            <Button loading={savingConfig} onClick={saveConfig}>
              保存执行配置
            </Button>
          </div>
        </div>
      )}

      {activeTab === 'permission' && (
        <div className="max-w-[760px] rounded-[6px] border border-line-1 bg-surface-card p-6">
          <p className="text-[14px] font-semibold text-ink-1">查看和编辑</p>
          <p className="mb-4 mt-1 text-xs leading-5 text-ink-4">
            允许成员查看和编辑测试计划（包括添加 / 移出用例、执行用例、修改计划设置）。管理员、计划负责人与项目可编辑成员始终拥有权限。
          </p>
          <SubjectEditor items={permItems} onChange={setPermItems} />
          <div className="mt-5">
            <Button loading={savingPerm} onClick={savePermissions}>
              保存权限
            </Button>
          </div>
        </div>
      )}

      {activeTab === 'danger' && (
        <div className="max-w-[720px] rounded-[6px] border border-danger/40 bg-danger/5 p-6">
          <p className="text-[15px] font-semibold text-danger">删除测试计划</p>
          <p className="mt-2 text-[13px] leading-6 text-ink-2">
            删除后，计划内的执行记录、执行结果备注与执行配置将一并删除，不影响用例库中的用例与已生成的测试报告。
          </p>
          <Button variant="danger" className="mt-4" icon={Trash2} onClick={() => setDeleteOpen(true)}>
            删除测试计划
          </Button>
        </div>
      )}

      <ConfirmModal
        open={deleteOpen}
        onClose={() => setDeleteOpen(false)}
        onConfirm={deletePlan}
        title="删除测试计划"
        content={`确定删除测试计划「${plan?.name || ''}」吗？计划内的执行记录会一并删除，不影响用例库与已生成的测试报告。`}
        danger
        confirmText="删除"
      />
    </Page>
  )
}