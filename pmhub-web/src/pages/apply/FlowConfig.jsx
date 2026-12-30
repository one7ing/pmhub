import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  ChevronRight,
  FileText,
  Move,
  Plus,
  Save,
  Trash2,
  UserRound,
  Workflow,
} from 'lucide-react'
import {
  Button,
  Empty,
  Field,
  Input,
  Loading,
  Page,
  PageHeader,
  Radio,
  Section,
  Select,
  Switch,
  Tabs,
  Tag,
  Textarea,
  Tip,
  toast,
} from '@/ui'
import { cn } from '@/lib/cn'
import {
  approvalFlowGetApi,
  approvalFlowNodesSaveApi,
  approvalTypeSaveApi,
  approvalUserOptionsApi,
  roleOptionApi,
} from '@/api/apply'
import ApproverPicker from '@/components/apply/ApproverPicker'
import FormDesigner from '@/components/apply/FormDesigner'
import { validateSchemaDraft } from '@/components/apply/formSchema'

const POST_ACTION_OPTIONS = [
  { label: '仅留档', value: 'NONE' },
  { label: '累加项目预算', value: 'UPDATE_PROJECT_BUDGET' },
]

const POST_ACTION_LABEL = {
  NONE: '仅留档',
  CREATE_PROJECT: '立项',
  UPDATE_PROJECT_BUDGET: '累加项目预算',
}

const APPROVER_TYPE_OPTIONS = [
  { label: '指定人员', value: 1 },
  { label: '按角色', value: 2 },
]

const MULTI_MODE_OPTIONS = [
  { label: '会签', value: 1 },
  { label: '或签', value: 2 },
  { label: '依次审批', value: 3 },
]

const MULTI_MODE_LABEL = {
  1: '会签',
  2: '或签',
  3: '依次审批',
}

const MULTI_MODE_DESC = {
  1: '该节点的所有审批人都通过后才进入下一节点',
  2: '任意一人通过即通过，其余待处理人自动取消',
  3: '按人员 ID 从小到大逐个审批，前一人通过后才轮到下一人',
}

const NODE_CODE_PATTERN = /^[A-Z][A-Z0-9_]{0,23}$/

let localNodeSeq = 0

function toEditableNode(node) {
  const persisted = node?.id !== null && node?.id !== undefined
  const ids = Array.isArray(node?.approverIds)
    ? node.approverIds.map(Number).filter((v) => Number.isFinite(v) && v > 0)
    : []
  return {
    key: persisted ? `node-${node.id}` : `local-${++localNodeSeq}`,
    persisted,
    nodeCode: node?.nodeCode || '',
    nodeName: node?.nodeName || '',
    approverType: Number(node?.approverType) === 2 ? 2 : 1,
    roleKey: node?.roleKey || '',
    roleName: node?.roleName || '',
    roleUserCount:
      node?.roleUserCount === null || node?.roleUserCount === undefined
        ? null
        : Number(node.roleUserCount),
    approverIds: ids,
    approvers: Array.isArray(node?.approvers) ? node.approvers : [],
    multiMode: MULTI_MODE_LABEL[Number(node?.multiMode)] ? Number(node.multiMode) : 1,
    enabled: Number(node?.enabled) === 1 ? 1 : 0,
    remark: node?.remark || '',
  }
}

/**
 * 审批类型配置页：基础信息与表单设计在「表单设计」Tab，流程节点在「流程节点」Tab。
 * 路由：/apply/flow/:flowKey
 */
export default function FlowConfig() {
  const { flowKey } = useParams()
  const navigate = useNavigate()
  const [detail, setDetail] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [tab, setTab] = useState('nodes')
  const [saving, setSaving] = useState(false)

  const [flowName, setFlowName] = useState('')
  const [remark, setRemark] = useState('')
  const [status, setStatus] = useState(0)
  const [formSchema, setFormSchema] = useState([])
  const [postAction, setPostAction] = useState('NONE')
  const [projectField, setProjectField] = useState('projectId')
  const [amountField, setAmountField] = useState('amount')
  const [errors, setErrors] = useState({})

  const [nodes, setNodes] = useState([])
  const [selectedKey, setSelectedKey] = useState(null)
  const [dragKey, setDragKey] = useState(null)
  const [userOptions, setUserOptions] = useState([])
  const [roleOptions, setRoleOptions] = useState([])

  const load = useCallback(
    async (preserveCode) => {
      setLoading(true)
      setLoadError('')
      try {
        const data = await approvalFlowGetApi(flowKey)
        setDetail(data)
        setFlowName(data.typeName || data.flowName || '')
        setRemark(data.remark || '')
        setStatus(Number(data.status) === 1 ? 1 : 0)
        setFormSchema(Array.isArray(data.formSchema) ? data.formSchema : [])
        const action = data.postAction || 'NONE'
        setPostAction(action === 'CREATE_PROJECT' ? 'NONE' : action)
        setProjectField(data.postConfig?.projectField || 'projectId')
        setAmountField(data.postConfig?.amountField || 'amount')
        const editableNodes = (data.nodes || []).map(toEditableNode)
        setNodes(editableNodes)
        setSelectedKey((prev) => {
          const matched = preserveCode
            ? editableNodes.find((item) => item.nodeCode === preserveCode)
            : null
          if (matched) return matched.key
          if (editableNodes.some((item) => item.key === prev)) return prev
          return editableNodes[0]?.key || null
        })
        setErrors({})
      } catch (e) {
        setLoadError(e?.message || '审批类型不存在或加载失败')
      } finally {
        setLoading(false)
      }
    },
    [flowKey]
  )

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    let cancelled = false
    const loadOptions = async () => {
      const [users, rawRoles] = await Promise.all([
        approvalUserOptionsApi().catch(() => []),
        roleOptionApi().catch(() => []),
      ])
      if (cancelled) return
      setUserOptions(Array.isArray(users) ? users : [])
      const list = Array.isArray(rawRoles) ? rawRoles : rawRoles?.data || rawRoles?.list || []
      const seen = new Set()
      const mapped = []
      list.forEach((role) => {
        if (!role || !role.roleKey || seen.has(role.roleKey)) return
        seen.add(role.roleKey)
        mapped.push({
          roleKey: role.roleKey,
          roleName: role.roleName || role.roleKey,
          userCount: role.userCount,
        })
      })
      setRoleOptions(mapped)
    }
    loadOptions()
    return () => {
      cancelled = true
    }
  }, [])

  const builtIn = detail?.builtIn === 1 || Number(detail?.builtIn) === 1
  const selectedNode = useMemo(
    () => nodes.find((item) => item.key === selectedKey) || null,
    [nodes, selectedKey]
  )

  const userOptionMap = useMemo(() => {
    const map = new Map()
    userOptions.forEach((item) => map.set(Number(item.userId), item))
    return map
  }, [userOptions])

  const roleOptionMap = useMemo(() => {
    const map = new Map()
    roleOptions.forEach((item) => map.set(item.roleKey, item))
    return map
  }, [roleOptions])

  const userName = (id) => {
    const item = userOptionMap.get(Number(id))
    return item ? item.nickName || item.userName || `用户#${id}` : `用户#${id}`
  }

  const roleCountOf = (node) => {
    if (!node?.roleKey) return null
    if (userOptions.length > 0) {
      return userOptions.filter((item) => (item.roleKeys || []).includes(node.roleKey)).length
    }
    return node.roleUserCount
  }

  const roleNameOf = (node) => {
    if (!node?.roleKey) return ''
    return roleOptionMap.get(node.roleKey)?.roleName || node.roleName || node.roleKey
  }

  const updateSelectedNode = (patch) => {
    setNodes((prev) =>
      prev.map((item) => (item.key === selectedKey ? { ...item, ...patch } : item))
    )
  }

  const changeApproverType = (approverType) => {
    if (approverType === 2) {
      updateSelectedNode({ approverType: 2, approverIds: [], multiMode: 1 })
    } else {
      updateSelectedNode({ approverType: 1, roleKey: '', roleName: '', roleUserCount: null, multiMode: 1 })
    }
  }

  const addNode = () => {
    let index = nodes.length + 1
    let code = `NODE_${index}`
    const usedCodes = new Set(nodes.map((item) => item.nodeCode))
    while (usedCodes.has(code)) {
      index += 1
      code = `NODE_${index}`
    }
    const key = `local-${++localNodeSeq}`
    const nextNode = {
      key,
      persisted: false,
      nodeCode: code,
      nodeName: '审批人',
      approverType: 1,
      roleKey: '',
      roleName: '',
      roleUserCount: null,
      approverIds: [],
      approvers: [],
      multiMode: 1,
      enabled: 0,
      remark: '',
    }
    setNodes((prev) => [...prev, nextNode])
    setSelectedKey(key)
  }

  const removeNode = (key) => {
    const index = nodes.findIndex((item) => item.key === key)
    const next = nodes.filter((item) => item.key !== key)
    setNodes(next)
    if (selectedKey === key) {
      setSelectedKey(next[Math.min(index, next.length - 1)]?.key || null)
    }
  }

  const moveNode = (key, direction) => {
    setNodes((prev) => {
      const index = prev.findIndex((item) => item.key === key)
      const target = index + direction
      if (index < 0 || target < 0 || target >= prev.length) return prev
      const next = [...prev]
      ;[next[index], next[target]] = [next[target], next[index]]
      return next
    })
  }

  const handleDrop = (targetKey) => {
    if (!dragKey || dragKey === targetKey) {
      setDragKey(null)
      return
    }
    setNodes((prev) => {
      const fromIndex = prev.findIndex((item) => item.key === dragKey)
      const toIndex = prev.findIndex((item) => item.key === targetKey)
      if (fromIndex < 0 || toIndex < 0 || fromIndex === toIndex) return prev
      const next = [...prev]
      const [moved] = next.splice(fromIndex, 1)
      next.splice(toIndex, 0, moved)
      return next
    })
    setDragKey(null)
  }

  const nodeSummary = (node) => {
    if (node.approverType === 2) {
      if (!node.roleKey) {
        return { hasValue: false, text: '请选择审批角色', sub: '', badge: '' }
      }
      const count = roleCountOf(node)
      return {
        hasValue: true,
        text: `按角色：${roleNameOf(node)}`,
        sub: count === null ? '' : count === 0 ? '当前角色暂无可用用户' : `当前角色共 ${count} 人`,
        badge: MULTI_MODE_LABEL[node.multiMode] || '',
      }
    }
    if (!node.approverIds?.length) {
      return { hasValue: false, text: '请选择审批人', sub: '', badge: '' }
    }
    const ids = [...node.approverIds].sort((a, b) => Number(a) - Number(b))
    const names = ids.slice(0, 2).map((id) => userName(id))
    const text = ids.length > 2 ? `${names.join('、')} 等 ${ids.length} 人` : names.join('、')
    return {
      hasValue: true,
      text,
      sub: '',
      badge: ids.length > 1 ? MULTI_MODE_LABEL[node.multiMode] || '' : '',
    }
  }

  const saveType = async () => {
    const errs = {}
    if (!flowName.trim()) errs.flowName = '请输入类型名称'
    else if (flowName.trim().length > 64) errs.flowName = '类型名称不能超过 64 个字'
    if ((remark || '').length > 500) errs.remark = '备注不能超过 500 个字'
    let payload
    if (builtIn) {
      // 内置类型仅允许修改基础信息：表单/终审动作按原样回传占位，后端会校验未发生变化
      payload = {
        id: detail.id,
        flowKey: detail.typeCode || detail.flowKey,
        flowName: flowName.trim(),
        status,
        remark: remark.trim() || undefined,
        formSchema: detail.formSchema || [],
        postAction: detail.postAction || 'NONE',
        postConfig: detail.postConfig || null,
      }
    } else {
      const schemaErr = validateSchemaDraft(formSchema)
      if (schemaErr) errs.formSchema = schemaErr
      if (postAction === 'UPDATE_PROJECT_BUDGET') {
        if (!projectField.trim()) errs.projectField = '请填写项目字段标识'
        if (!amountField.trim()) errs.amountField = '请填写金额字段标识'
        const keys = formSchema.map((f) => f.key)
        if (projectField.trim() && !keys.includes(projectField.trim())) {
          errs.projectField = `表单中不存在字段「${projectField.trim()}」`
        }
        if (amountField.trim() && !keys.includes(amountField.trim())) {
          errs.amountField = `表单中不存在字段「${amountField.trim()}」`
        }
      }
      payload = {
        id: detail.id,
        flowKey: detail.typeCode || detail.flowKey,
        flowName: flowName.trim(),
        status,
        remark: remark.trim() || undefined,
        formSchema,
        postAction,
        postConfig:
          postAction === 'UPDATE_PROJECT_BUDGET'
            ? { projectField: projectField.trim(), amountField: amountField.trim(), budgetMode: 'ADD' }
            : null,
      }
    }
    setErrors(errs)
    if (Object.keys(errs).length) {
      toast.error(Object.values(errs)[0])
      if (errs.formSchema) setTab('form')
      return
    }
    setSaving(true)
    try {
      await approvalTypeSaveApi(payload)
      toast.success('配置已保存')
      await load()
    } catch {
      /* http 层已提示后端原因 */
    } finally {
      setSaving(false)
    }
  }

  const validateNodeDraft = () => {
    if (nodes.length === 0) return '至少要保留一个审批节点'
    const codes = new Set()
    let enabledCount = 0
    for (let i = 0; i < nodes.length; i += 1) {
      const node = nodes[i]
      const position = i + 1
      const code = (node.nodeCode || '').trim()
      if (!code) return `第 ${position} 级的节点编码不能为空`
      if (!NODE_CODE_PATTERN.test(code)) {
        return `第 ${position} 级的节点编码只能用大写字母、数字和下划线，且以字母开头`
      }
      if (codes.has(code)) return `节点编码重复：${code}`
      codes.add(code)
      const name = (node.nodeName || '').trim()
      if (!name) return `第 ${position} 级的节点名称不能为空`
      if (name.length > 32) return `第 ${position} 级的节点名称不能超过 32 个字`
      if ((node.remark || '').length > 200) return `第 ${position} 级节点备注不能超过 200 个字`
      if (node.approverType === 2) {
        if (!node.roleKey) return `第 ${position} 级必须选择审批角色`
      } else {
        if (!node.approverIds?.length) return `第 ${position} 级必须选择指定人员`
        if (node.approverIds.length > 1 && !MULTI_MODE_LABEL[Number(node.multiMode)]) {
          return `第 ${position} 级有多个审批人，请选择会签、或签或依次审批`
        }
      }
      if (Number(node.enabled) === 0) enabledCount += 1
    }
    if (enabledCount === 0) return '至少要有一个启用的节点，否则新提交的单子没有地方可去'
    return ''
  }

  const saveNodes = async () => {
    const message = validateNodeDraft()
    if (message) {
      toast.error(message)
      return
    }
    const keepCode = selectedNode?.nodeCode
    const payloadNodes = nodes.map((node) => {
      const ids = [...(node.approverIds || [])].map(Number).filter(Boolean).sort((a, b) => a - b)
      const specified = node.approverType === 1
      return {
        nodeCode: node.nodeCode.trim(),
        nodeName: node.nodeName.trim(),
        approverType: node.approverType,
        roleKey: specified ? null : node.roleKey,
        approverIds: specified ? ids : [],
        multiMode: specified && ids.length <= 1 ? 1 : Number(node.multiMode) || 1,
        enabled: Number(node.enabled) === 1 ? 1 : 0,
        remark: (node.remark || '').trim() || null,
      }
    })
    setSaving(true)
    try {
      await approvalFlowNodesSaveApi({
        flowKey: detail.typeCode || detail.flowKey,
        nodes: payloadNodes,
      })
      toast.success('流程节点已保存')
      await load(keepCode)
    } catch {
      /* http 层已提示后端原因 */
    } finally {
      setSaving(false)
    }
  }

  const save = async () => {
    if (tab === 'nodes') {
      await saveNodes()
      return
    }
    await saveType()
  }

  if (loading) {
    return (
      <Page>
        <Loading />
      </Page>
    )
  }

  if (loadError || !detail) {
    return (
      <Page>
        <Empty
          title="无法打开审批类型配置"
          description={loadError || '审批类型不存在，可能已被删除'}
          action={<Button onClick={() => navigate('/apply/flow')}>返回审批类型管理</Button>}
        />
      </Page>
    )
  }

  const selectedFallback = {}
  ;(selectedNode?.approvers || []).forEach((item) => {
    selectedFallback[Number(item.userId)] = item.nickName
  })
  const roleSelectOptions = roleOptions.map((role) => ({
    label: role.roleName,
    value: role.roleKey,
  }))
  if (
    selectedNode?.roleKey &&
    !roleSelectOptions.some((option) => option.value === selectedNode.roleKey)
  ) {
    roleSelectOptions.push({
      label: selectedNode.roleName || selectedNode.roleKey,
      value: selectedNode.roleKey,
    })
  }
  const selectedRoleCount = selectedNode ? roleCountOf(selectedNode) : null
  const showMultiMode =
    selectedNode && (selectedNode.approverType === 2 || selectedNode.approverIds.length > 1)

  return (
    <Page>
      <PageHeader
        back={
          <Button variant="ghost" size="sm" icon={ArrowLeft} onClick={() => navigate('/apply/flow')}>
            返回
          </Button>
        }
        title={`${detail.typeName || detail.flowName} · 配置`}
        description={
          <span className="inline-flex flex-wrap items-center gap-2">
            <span className="font-mono text-xs text-ink-2">{detail.typeCode || detail.flowKey}</span>
            {builtIn && <Tag tone="info">内置</Tag>}
            {status === 0 ? <Tag tone="success" dot>启用</Tag> : <Tag dot>停用</Tag>}
            <span>终审后动作：{POST_ACTION_LABEL[detail.postAction] || '仅留档'}</span>
          </span>
        }
        extra={
          <Button variant="primary" icon={Save} loading={saving} onClick={save}>
            {tab === 'nodes' ? '保存流程配置' : '保存配置'}
          </Button>
        }
        tabs={
          <Tabs
            value={tab}
            onChange={setTab}
            items={[
              { key: 'nodes', label: '流程节点', icon: Workflow, count: nodes.length },
              { key: 'form', label: '表单设计', icon: FileText },
            ]}
          />
        }
      />

      {tab === 'form' && (
        <div className="space-y-4">
          <Section title="基础信息" bodyClassName="p-4">
            <div className="grid gap-x-4 sm:grid-cols-2">
              <Field label="类型名称" required vertical error={errors.flowName}>
                <Input
                  value={flowName}
                  maxLength={64}
                  onChange={(e) => setFlowName(e.target.value)}
                />
              </Field>
              <Field label="类型编码" vertical>
                <Input value={detail.typeCode || detail.flowKey} disabled />
              </Field>
              <Field label="状态" vertical>
                <div className="flex h-8 items-center gap-3">
                  <Switch
                    checked={status === 0}
                    onChange={(on) => setStatus(on ? 0 : 1)}
                    label={status === 0 ? '启用' : '停用'}
                  />
                  {status === 1 && <span className="text-xs text-ink-3">停用后新提交不可选，在途单据不受影响</span>}
                </div>
              </Field>
              <Field label="终审后动作" vertical>
                {builtIn ? (
                  <div className="flex h-8 items-center text-[13px] text-ink-1">
                    {POST_ACTION_LABEL[detail.postAction] || '仅留档'}
                    <span className="ml-2 text-xs text-ink-3">由系统维护</span>
                  </div>
                ) : (
                  <Select
                    value={postAction}
                    options={POST_ACTION_OPTIONS}
                    clearable={false}
                    onChange={(v) => setPostAction(v || 'NONE')}
                  />
                )}
              </Field>
              <Field label="备注" vertical className="sm:col-span-2" error={errors.remark}>
                <Textarea
                  rows={2}
                  value={remark}
                  maxLength={500}
                  placeholder="给管理员看的说明，可留空"
                  onChange={(e) => setRemark(e.target.value)}
                />
              </Field>
            </div>

            {!builtIn && postAction === 'UPDATE_PROJECT_BUDGET' && (
              <div className="mt-1 rounded-[6px] border border-line-2 bg-surface-header p-3">
                <div className="mb-2 text-xs text-ink-3">
                  终审通过后按表单中的项目字段与金额字段，累加到关联项目的预算（budgetMode=ADD）。
                </div>
                <div className="grid gap-x-4 sm:grid-cols-2">
                  <Field label="项目字段标识" required vertical error={errors.projectField}>
                    <Input value={projectField} placeholder="例如：projectId" onChange={(e) => setProjectField(e.target.value)} />
                  </Field>
                  <Field label="金额字段标识" required vertical error={errors.amountField}>
                    <Input value={amountField} placeholder="例如：amount" onChange={(e) => setAmountField(e.target.value)} />
                  </Field>
                </div>
              </div>
            )}
          </Section>

          {builtIn && (
            <Tip>
              内置类型表单由系统维护，可调整流程节点；此处表单为只读展示。如需修改名称、备注或启停状态，可直接编辑后点击右上角「保存配置」。
            </Tip>
          )}

          <Section
            title="申报表单"
            description={builtIn ? '只读' : '拖拽排序，右侧编辑字段属性'}
          >
            <FormDesigner value={formSchema} onChange={setFormSchema} readOnly={builtIn} />
            {errors.formSchema && <div className="mt-2 text-xs text-danger">{errors.formSchema}</div>}
          </Section>
        </div>
      )}

      {tab === 'nodes' && (
        <div className="overflow-hidden rounded-[10px] border border-line-2">
          <div className="flex min-h-[640px] flex-col lg:flex-row">
            {/* 左侧：纵向流程图 */}
            <div className="min-w-0 flex-1 bg-[#f4f6fb] px-5 py-8 sm:px-10">
              <div className="mx-auto w-full max-w-[460px]">
                <div className="flex h-[54px] items-center justify-center gap-2 rounded-[8px] border border-[#3b82f6] bg-white text-[15px] font-semibold text-[#2563eb] shadow-[0_1px_2px_rgba(15,23,42,0.04)]">
                  <UserRound size={18} strokeWidth={1.9} />
                  <span>发起人</span>
                </div>

                {nodes.map((node, index) => {
                  const active = node.key === selectedKey
                  const summary = nodeSummary(node)
                  return (
                    <div key={node.key}>
                      <div className="mx-auto h-6 w-px bg-[#d5dbe7]" />
                      <div
                        role="button"
                        tabIndex={0}
                        draggable
                        onDragStart={(event) => {
                          setDragKey(node.key)
                          event.dataTransfer.effectAllowed = 'move'
                          event.dataTransfer.setData('text/plain', node.key)
                        }}
                        onDragOver={(event) => {
                          if (dragKey && dragKey !== node.key) event.preventDefault()
                        }}
                        onDrop={(event) => {
                          event.preventDefault()
                          handleDrop(node.key)
                        }}
                        onDragEnd={() => setDragKey(null)}
                        onClick={() => setSelectedKey(node.key)}
                        onKeyDown={(event) => {
                          if (event.key === 'Enter' || event.key === ' ') {
                            event.preventDefault()
                            setSelectedKey(node.key)
                          }
                        }}
                        className={cn(
                          'group cursor-pointer overflow-hidden rounded-[8px] border bg-white shadow-[0_1px_3px_rgba(15,23,42,0.06)] transition-all duration-150 focus-ring',
                          active
                            ? 'border-[#f28c28] shadow-[0_0_0_2px_rgba(242,140,40,0.18)]'
                            : 'border-[#e4e9f1] hover:border-[#f5b46c]'
                        )}
                      >
                        <div
                          className="flex h-9 items-center justify-between px-3 text-white"
                          style={{ background: 'linear-gradient(90deg, #f6a13a 0%, #f28a2e 100%)' }}
                        >
                          <span className="flex min-w-0 items-center gap-1.5 text-[13px] font-semibold">
                            <UserRound size={15} strokeWidth={2} className="shrink-0" />
                            <span className="truncate">{node.nodeName?.trim() || '审批人'}</span>
                            {Number(node.enabled) === 1 && (
                              <span className="shrink-0 rounded bg-white/25 px-1.5 py-0.5 text-[11px] font-normal">
                                停用
                              </span>
                            )}
                          </span>
                          <span className="flex shrink-0 items-center gap-0.5">
                            <button
                              type="button"
                              title="上移节点"
                              aria-label="上移节点"
                              disabled={index === 0}
                              onClick={(event) => {
                                event.stopPropagation()
                                moveNode(node.key, -1)
                              }}
                              className="inline-flex h-6 w-6 items-center justify-center rounded-[4px] text-white/85 transition-colors hover:bg-white/20 hover:text-white disabled:cursor-not-allowed disabled:opacity-35"
                            >
                              <ArrowUp size={14} />
                            </button>
                            <button
                              type="button"
                              title="下移节点"
                              aria-label="下移节点"
                              disabled={index === nodes.length - 1}
                              onClick={(event) => {
                                event.stopPropagation()
                                moveNode(node.key, 1)
                              }}
                              className="inline-flex h-6 w-6 items-center justify-center rounded-[4px] text-white/85 transition-colors hover:bg-white/20 hover:text-white disabled:cursor-not-allowed disabled:opacity-35"
                            >
                              <ArrowDown size={14} />
                            </button>
                            <span
                              title="拖动排序"
                              className="inline-flex h-6 w-6 cursor-grab items-center justify-center rounded-[4px] text-white/85 transition-colors hover:bg-white/20 hover:text-white"
                            >
                              <Move size={14} />
                            </span>
                            <button
                              type="button"
                              title="删除节点"
                              aria-label="删除节点"
                              onClick={(event) => {
                                event.stopPropagation()
                                removeNode(node.key)
                              }}
                              className="inline-flex h-6 w-6 items-center justify-center rounded-[4px] text-white/85 transition-colors hover:bg-white/20 hover:text-white"
                            >
                              <Trash2 size={14} />
                            </button>
                          </span>
                        </div>
                        <div className="flex min-h-[58px] items-center gap-3 px-4 py-2.5">
                          <div className="min-w-0 flex-1">
                            <div
                              className={cn(
                                'truncate text-[14px]',
                                summary.hasValue ? 'text-ink-1' : 'text-ink-5'
                              )}
                            >
                              {summary.text}
                            </div>
                            {summary.sub && (
                              <div
                                className={cn(
                                  'mt-0.5 truncate text-xs',
                                  summary.sub.includes('暂无') ? 'text-warning' : 'text-ink-3'
                                )}
                              >
                                {summary.sub}
                              </div>
                            )}
                          </div>
                          {summary.badge && (
                            <span className="shrink-0 rounded-[4px] bg-[#fff3e6] px-2 py-0.5 text-[11px] text-[#c76a12]">
                              {summary.badge}
                            </span>
                          )}
                          <ChevronRight size={16} strokeWidth={1.9} className="shrink-0 text-ink-4" />
                        </div>
                      </div>
                    </div>
                  )
                })}

                {nodes.length === 0 && (
                  <>
                    <div className="mx-auto h-6 w-px bg-[#d5dbe7]" />
                    <div className="rounded-[8px] border border-dashed border-[#cbd5e1] bg-white/70 px-4 py-6 text-center text-[13px] text-ink-3">
                      还没有审批节点，点击下方按钮添加
                    </div>
                  </>
                )}

                <div className="mx-auto h-6 w-px bg-[#d5dbe7]" />
                <div className="flex items-center justify-center">
                  <button
                    type="button"
                    onClick={addNode}
                    className="inline-flex h-8 items-center gap-1 rounded-[6px] border border-[#8ab9ff] bg-white px-4 text-[13px] font-medium text-[#2563eb] transition-colors hover:border-[#3b82f6] hover:bg-[#eff6ff] focus-ring"
                  >
                    <Plus size={15} strokeWidth={2} />
                    添加审批人
                  </button>
                </div>
              </div>
            </div>

            {/* 右侧：节点设置 */}
            <div className="w-full shrink-0 border-t border-line-2 bg-white lg:w-[420px] lg:border-l lg:border-t-0">
              <div className="flex h-[52px] items-center border-b border-line-2 px-6 text-[15px] font-semibold text-ink-0">
                节点设置
              </div>
              <div className="p-6">
                {!selectedNode ? (
                  <div className="py-16">
                    <Empty
                      title="请选择左侧审批节点"
                      description="点击流程图中的卡片，在这里配置节点名称、审批人员与多人审批方式"
                    />
                  </div>
                ) : (
                  <>
                    <Field label="节点名称" required labelWidth={84}>
                      <Input
                        value={selectedNode.nodeName}
                        maxLength={32}
                        placeholder="指定成员"
                        onChange={(event) => updateSelectedNode({ nodeName: event.target.value })}
                      />
                    </Field>
                    <Field label="节点编码" required labelWidth={84}>
                      <Input
                        value={selectedNode.nodeCode}
                        maxLength={24}
                        disabled={selectedNode.persisted}
                        placeholder="例如 DEPT_REVIEW"
                        onChange={(event) =>
                          updateSelectedNode({ nodeCode: event.target.value.toUpperCase() })
                        }
                      />
                    </Field>
                    <Field label="人员来源" required labelWidth={84}>
                      <Select
                        value={selectedNode.approverType}
                        options={APPROVER_TYPE_OPTIONS}
                        clearable={false}
                        onChange={(value) => changeApproverType(Number(value) || 1)}
                      />
                    </Field>

                    {selectedNode.approverType === 1 ? (
                      <Field label="选择成员" required labelWidth={84}>
                        <ApproverPicker
                          value={selectedNode.approverIds}
                          options={userOptions}
                          fallbackById={selectedFallback}
                          onChange={(ids) =>
                            updateSelectedNode({
                              approverIds: ids,
                              multiMode: ids.length > 1 ? selectedNode.multiMode || 1 : 1,
                            })
                          }
                        />
                        {selectedNode.approverIds.length > 0 && (
                          <div className="mt-1.5 text-xs text-ink-3">
                            已选 {selectedNode.approverIds.length} 人
                            {selectedNode.approverIds.length > 1 ? '，请选择多人审批方式' : ''}
                          </div>
                        )}
                      </Field>
                    ) : (
                      <Field label="审批角色" required labelWidth={84}>
                        <Select
                          value={selectedNode.roleKey}
                          options={roleSelectOptions}
                          placeholder="请选择审批角色"
                          clearable={false}
                          onChange={(value) => {
                            const role = roleOptions.find((item) => item.roleKey === value)
                            updateSelectedNode({
                              roleKey: value || '',
                              roleName: role?.roleName || '',
                              roleUserCount:
                                value && userOptions.length > 0
                                  ? userOptions.filter((item) =>
                                      (item.roleKeys || []).includes(value)
                                    ).length
                                  : null,
                            })
                          }}
                        />
                        {selectedNode.roleKey ? (
                          <div
                            className={cn(
                              'mt-1.5 text-xs',
                              selectedRoleCount === 0 ? 'text-warning' : 'text-ink-3'
                            )}
                          >
                            {selectedRoleCount === 0
                              ? '当前角色暂无可用用户，提交审批单时会失败'
                              : `当前角色共 ${selectedRoleCount ?? selectedNode.roleUserCount ?? 0} 人`}
                          </div>
                        ) : (
                          <div className="mt-1.5 text-xs text-ink-3">
                            审批人将在提交时按角色解析
                          </div>
                        )}
                      </Field>
                    )}

                    {showMultiMode && (
                      <Field label="多人审批" required labelWidth={84}>
                        <div className="flex flex-wrap items-center gap-x-5 gap-y-2 pt-1.5">
                          {MULTI_MODE_OPTIONS.map((option) => (
                            <Radio
                              key={option.value}
                              checked={Number(selectedNode.multiMode) === option.value}
                              label={option.label}
                              onChange={() => updateSelectedNode({ multiMode: option.value })}
                            />
                          ))}
                        </div>
                        <div className="mt-1.5 text-xs leading-5 text-ink-3">
                          {MULTI_MODE_DESC[Number(selectedNode.multiMode) || 1]}
                        </div>
                      </Field>
                    )}

                    <Field label="节点状态" labelWidth={84}>
                      <div className="flex h-8 items-center gap-3">
                        <Switch
                          checked={Number(selectedNode.enabled) === 0}
                          onChange={(on) => updateSelectedNode({ enabled: on ? 0 : 1 })}
                          label={Number(selectedNode.enabled) === 0 ? '启用' : '停用'}
                        />
                      </div>
                    </Field>
                    <Field label="备注" labelWidth={84}>
                      <Textarea
                        rows={3}
                        value={selectedNode.remark}
                        maxLength={200}
                        placeholder="可选，最多 200 字"
                        onChange={(event) => updateSelectedNode({ remark: event.target.value })}
                      />
                    </Field>
                    <div className="mt-5 rounded-[6px] border border-line-2 bg-surface-header px-3 py-2.5 text-xs leading-5 text-ink-3">
                      当前节点：{selectedNode.nodeCode || '未填写编码'} · 按流程顺序保存后，新提交的单据按此流程展开；已提交在途单据不受影响。
                    </div>
                  </>
                )}
              </div>
            </div>
          </div>
        </div>
      )}
    </Page>
  )
}