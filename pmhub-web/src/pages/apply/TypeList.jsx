import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Plus, RefreshCw } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  SearchInput,
  Select,
  Button,
  DataTable,
  Tag,
  Modal,
  ConfirmModal,
  Empty,
  Field,
  Input,
  Textarea,
  toast,
} from '@/ui'
import {
  approvalFlowListApi,
  approvalTypeSaveApi,
  approvalTypeStatusApi,
  approvalTypeDeleteApi,
} from '@/api/apply'
import FormDesigner from '@/components/apply/FormDesigner'
import { validateSchemaDraft } from '@/components/apply/formSchema'

const POST_ACTION_LABEL = {
  NONE: '仅留档',
  CREATE_PROJECT: '立项',
  UPDATE_PROJECT_BUDGET: '累加项目预算',
}

function formatTime(v) {
  if (!v) return '—'
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return String(v).replace('T', ' ').slice(0, 16)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

const DEFAULT_NEW_SCHEMA = [
  {
    key: 'reason',
    label: '申报事由',
    type: 'textarea',
    required: true,
    placeholder: '请说明申报原因和用途',
    maxLength: 500,
  },
]

export default function TypeList() {
  const navigate = useNavigate()
  const [list, setList] = useState([])
  const [loading, setLoading] = useState(false)
  const [keyword, setKeyword] = useState('')
  const [status, setStatus] = useState('all')
  const [reloadTick, setReloadTick] = useState(0)
  const timerRef = useRef(null)

  const [createOpen, setCreateOpen] = useState(false)
  const [modalSeed, setModalSeed] = useState(0)
  const [saving, setSaving] = useState(false)
  const [form, setForm] = useState({ flowName: '', flowKey: '', remark: '', formSchema: DEFAULT_NEW_SCHEMA })
  const [formErrors, setFormErrors] = useState({})
  const [statusTarget, setStatusTarget] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [actionLoading, setActionLoading] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const params = {}
      if (keyword.trim()) params.keyword = keyword.trim()
      if (status !== 'all') params.status = Number(status)
      const data = await approvalFlowListApi(params)
      setList(Array.isArray(data) ? data : [])
    } catch {
      setList([])
    } finally {
      setLoading(false)
    }
  }, [keyword, status])

  useEffect(() => {
    load()
  }, [load, reloadTick])

  useEffect(() => {
    if (timerRef.current) clearTimeout(timerRef.current)
    timerRef.current = setTimeout(() => setReloadTick((t) => t + 1), 260)
    return () => clearTimeout(timerRef.current)
  }, [keyword])

  const openCreate = () => {
    setForm({ flowName: '', flowKey: '', remark: '', formSchema: DEFAULT_NEW_SCHEMA })
    setFormErrors({})
    setModalSeed((s) => s + 1)
    setCreateOpen(true)
  }

  const closeCreate = () => {
    if (saving) return
    setCreateOpen(false)
  }

  const validateCreate = () => {
    const errs = {}
    if (!form.flowName.trim()) errs.flowName = '请输入类型名称'
    else if (form.flowName.trim().length > 64) errs.flowName = '类型名称不能超过 64 个字'
    if (!form.flowKey.trim()) errs.flowKey = '请输入类型编码'
    else if (!KEY_PATTERN_TYPE.test(form.flowKey.trim())) {
      errs.flowKey = '编码需以大写字母开头，仅含大写字母、数字、下划线，≤32 位'
    }
    if ((form.remark || '').length > 500) errs.remark = '备注不能超过 500 个字'
    const schemaErr = validateSchemaDraft(form.formSchema)
    if (schemaErr) errs.formSchema = schemaErr
    return errs
  }

  const submitCreate = async () => {
    const errs = validateCreate()
    setFormErrors(errs)
    if (Object.keys(errs).length) {
      if (errs.formSchema) toast.error(errs.formSchema)
      return
    }
    setSaving(true)
    try {
      await approvalTypeSaveApi({
        flowKey: form.flowKey.trim(),
        flowName: form.flowName.trim(),
        status: 0,
        formSchema: form.formSchema,
        postAction: 'NONE',
        postConfig: null,
        remark: form.remark.trim() || undefined,
      })
      toast.success('审批类型已创建，可继续配置流程节点')
      setCreateOpen(false)
      load()
    } catch {
      /* http 层已 toast 后端具体原因 */
    } finally {
      setSaving(false)
    }
  }

  const confirmStatus = async () => {
    if (!statusTarget) return
    setActionLoading(true)
    try {
      const nextStatus = statusTarget.status === 0 ? 1 : 0
      await approvalTypeStatusApi({ id: statusTarget.id, status: nextStatus })
      toast.success(nextStatus === 1 ? '已停用，在途单据不受影响' : '已启用')
      setStatusTarget(null)
      load()
    } catch {
      /* http 层已提示 */
    } finally {
      setActionLoading(false)
    }
  }

  const confirmDelete = async () => {
    if (!deleteTarget) return
    setActionLoading(true)
    try {
      await approvalTypeDeleteApi(deleteTarget.id)
      toast.success('审批类型已删除')
      setDeleteTarget(null)
      load()
    } catch {
      /* http 层已提示 */
    } finally {
      setActionLoading(false)
    }
  }

  const columns = useMemo(() => [
    {
      key: 'flowName',
      title: '类型名称',
      render: (row) => (
        <div className="flex items-center gap-2">
          <span className="font-medium text-ink-1">{row.flowName}</span>
          {row.builtIn === 1 && <Tag tone="info">内置</Tag>}
        </div>
      ),
    },
    {
      key: 'flowKey',
      title: '类型编码',
      width: 150,
      render: (row) => <span className="font-mono text-xs text-ink-2">{row.flowKey}</span>,
    },
    {
      key: 'status',
      title: '状态',
      width: 80,
      render: (row) => (row.status === 0 ? <Tag tone="success" dot>启用</Tag> : <Tag dot>停用</Tag>),
    },
    {
      key: 'postAction',
      title: '终审后动作',
      width: 120,
      render: (row) => POST_ACTION_LABEL[row.postAction] || row.postAction || '仅留档',
    },
    {
      key: 'pendingCount',
      title: '在途数量',
      width: 90,
      align: 'right',
      render: (row) => <span className="tabular-nums">{row.pendingCount ?? 0}</span>,
    },
    {
      key: 'applyCount',
      title: '累计申报',
      width: 90,
      align: 'right',
      render: (row) => <span className="tabular-nums text-ink-2">{row.applyCount ?? 0}</span>,
    },
    {
      key: 'updatedTime',
      title: '更新时间',
      width: 150,
      render: (row) => <span className="text-ink-3">{formatTime(row.updatedTime)}</span>,
    },
    {
      key: 'actions',
      title: '操作',
      width: 230,
      sticky: 'right',
      render: (row) => (
        <div className="flex items-center gap-1">
          <Button size="sm" variant="text" onClick={() => navigate(`/apply/flow/${row.flowKey}`)}>
            配置表单与流程
          </Button>
          <Button
            size="sm"
            variant="text"
            onClick={() => setStatusTarget(row)}
          >
            {row.status === 0 ? '停用' : '启用'}
          </Button>
          <Button
            size="sm"
            variant="text"
            disabled={row.builtIn === 1}
            title={row.builtIn === 1 ? '内置类型不可删除，可停用' : '删除类型'}
            className={row.builtIn === 1 ? '!text-ink-4' : '!text-danger'}
            onClick={() => {
              if (row.builtIn === 1) return
              setDeleteTarget(row)
            }}
          >
            删除
          </Button>
        </div>
      ),
    },
  ], [navigate])

  return (
    <Page>
      <PageHeader
        title="审批类型管理"
        description="统一维护项目申报、预算申报及自建申报类型：配置动态表单与固定审批流程，停用后不影响在途单据。"
        extra={
          <>
            <Button icon={RefreshCw} onClick={() => load()} loading={loading}>刷新</Button>
            <Button variant="primary" icon={Plus} onClick={openCreate}>新建审批类型</Button>
          </>
        }
      />

      <Toolbar>
        <SearchInput
          value={keyword}
          onChange={setKeyword}
          placeholder="搜索类型名称或编码"
          className="w-[260px]"
        />
        <Select
          value={status}
          onChange={(v) => setStatus(v ?? 'all')}
          options={[
            { label: '全部状态', value: 'all' },
            { label: '启用', value: '0' },
            { label: '停用', value: '1' },
          ]}
          clearable={false}
          className="w-[128px]"
        />
        <span className="ml-auto text-xs text-ink-3">共 {list.length} 个审批类型</span>
      </Toolbar>

      <div className="pm-card mt-3 overflow-hidden">
        <DataTable
          columns={columns}
          data={list}
          loading={loading}
          rowKey="id"
          empty={
            <Empty
              title="暂无审批类型"
              description="点击「新建审批类型」创建自定义申报，或检查筛选条件"
              action={<Button variant="primary" icon={Plus} onClick={openCreate}>新建审批类型</Button>}
            />
          }
        />
      </div>

      <Modal
        open={createOpen}
        onClose={closeCreate}
        title="新建审批类型"
        subtitle="先填写基础信息并设计申报表单；创建后进入「配置表单与流程」继续配置审批节点并启用。"
        width={1040}
        footer={
          <>
            <Button onClick={closeCreate} disabled={saving}>取消</Button>
            <Button variant="primary" onClick={submitCreate} loading={saving}>保存类型</Button>
          </>
        }
      >
        <div className="space-y-4 pb-2" key={modalSeed}>
          <div className="grid gap-x-4 gap-y-1 sm:grid-cols-2">
            <Field label="类型名称" required vertical error={formErrors.flowName}>
              <Input
                value={form.flowName}
                maxLength={64}
                placeholder="例如：差旅申报"
                onChange={(e) => setForm((f) => ({ ...f, flowName: e.target.value }))}
              />
            </Field>
            <Field label="类型编码" required vertical error={formErrors.flowKey}>
              <Input
                value={form.flowKey}
                maxLength={32}
                placeholder="例如：TRAVEL_APPLY（创建后不可修改）"
                onChange={(e) => setForm((f) => ({ ...f, flowKey: e.target.value.toUpperCase() }))}
              />
            </Field>
            <Field label="备注" vertical className="sm:col-span-2" error={formErrors.remark}>
              <Textarea
                rows={2}
                value={form.remark}
                maxLength={500}
                placeholder="给管理员看的说明，可留空"
                onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))}
              />
            </Field>
          </div>
          <div>
            <div className="mb-2 flex items-center gap-2">
              <span className="text-[13px] font-medium text-ink-1">申报表单设计</span>
              <span className="text-xs text-ink-3">拖拽或点上下箭头调整字段顺序，右侧实时预览</span>
            </div>
            <FormDesigner
              value={form.formSchema}
              onChange={(formSchema) => {
                setForm((f) => ({ ...f, formSchema }))
                if (formErrors.formSchema) setFormErrors((e) => ({ ...e, formSchema: '' }))
              }}
            />
            {formErrors.formSchema && <div className="mt-2 text-xs text-danger">{formErrors.formSchema}</div>}
          </div>
        </div>
      </Modal>

      <ConfirmModal
        open={!!statusTarget}
        onClose={() => !actionLoading && setStatusTarget(null)}
        onConfirm={confirmStatus}
        title={statusTarget?.status === 0 ? '停用审批类型' : '启用审批类型'}
        content={
          statusTarget?.status === 0
            ? `确认停用「${statusTarget?.flowName}」？停用后新提交不可选，在途单据不受影响。`
            : `确认启用「${statusTarget?.flowName}」？启用后发起申报时即可选择该类型。`
        }
        confirmText={statusTarget?.status === 0 ? '确认停用' : '确认启用'}
        danger={statusTarget?.status === 0}
      />

      <ConfirmModal
        open={!!deleteTarget}
        onClose={() => !actionLoading && setDeleteTarget(null)}
        onConfirm={confirmDelete}
        title="删除审批类型"
        content={`确认删除「${deleteTarget?.flowName}」？仅自建且从未有申报单的类型可以删除，删除后不可恢复。`}
        confirmText="确认删除"
        danger
      />
    </Page>
  )
}

const KEY_PATTERN_TYPE = /^[A-Z][A-Z0-9_]{0,31}$/