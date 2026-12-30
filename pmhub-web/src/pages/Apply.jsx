import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Plus, ArrowRight, X, Download, Pencil, Trash2 } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  DataTable,
  Tag,
  ApprovalStatus,
  Avatar,
  EntityIcon,
  Pagination,
  SearchInput,
  Select,
  Tabs,
  Modal,
  Field,
  Input,
  Empty,
  ColumnSettingsButton,
  ConfirmModal,
  toast,
} from '@/ui'
import {
  applyPageApi,
  applyTodoApi,
  applyDashboardApi,
  applyDetailApi,
  applySaveApi,
  applySubmitApi,
  applyDeleteApi,
} from '@/api/task'
import { approvalFlowEnabledApi } from '@/api/apply'
import { applyExportTaskApi } from '@/api/asyncTask'
import ExportButton from '@/components/file/ExportButton'
import { projectListApi } from '@/api/project'
import DynamicForm from '@/components/apply/DynamicForm'
import { validateDynamicForm } from '@/components/apply/formSchema'
import { fromNow } from '@/lib/format'
import { useAuthStore } from '@/store/auth'
import { useHighlightRow } from '@/lib/useHighlight'
import { useSessionState } from '@/lib/useSessionState'
import { useColumnPreferences } from '@/lib/useColumnPreferences'

// 待办节点的多人审批模式快照：1 会签 2 或签 3 依次
const MULTI_MODE_TEXT = { 1: '会签', 2: '或签', 3: '依次' }

const APPLY_COLUMN_OPTIONS = [
  { key: 'title', title: '标题' },
  { key: 'typeName', title: '类型' },
  { key: 'applicantName', title: '申请人' },
  { key: 'bizProjectName', title: '关联项目' },
  { key: 'budget', title: '金额' },
  { key: 'status', title: '状态' },
  { key: 'createdAt', title: '时间' },
  { key: 'op', title: '', hideable: false },
]

const TODO_COLUMN_OPTIONS = [
  { key: 'title', title: '标题' },
  { key: 'typeName', title: '类型' },
  { key: 'applicantName', title: '申请人' },
  { key: 'bizProjectName', title: '关联项目' },
  { key: 'budget', title: '金额' },
  { key: 'node', title: '当前节点' },
  { key: 'status', title: '状态' },
  { key: 'createdAt', title: '时间' },
  { key: 'op', title: '', hideable: false },
]

const parseSchema = (raw) => {
  if (Array.isArray(raw)) return raw
  if (!raw) return []
  try {
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export default function Apply() {
  const navigate = useNavigate()
  const [sp, setSp] = useSearchParams()
  const locationKey = sp.toString()
  const tab = sp.get('tab') === 'todo' ? 'todo' : 'my'
  const [kw, setKw] = useSessionState('pmhub:apply:kw', '')
  const [status, setStatus] = useSessionState('pmhub:apply:status', null)
  const [typeCode, setTypeCode] = useSessionState('pmhub:apply:typeCode', null)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useSessionState('pmhub:apply:pageSize', 10)
  const columnOptions = tab === 'todo' ? TODO_COLUMN_OPTIONS : APPLY_COLUMN_OPTIONS
  const columnPrefs = useColumnPreferences('apply-list', columnOptions)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [stats, setStats] = useState(null)
  const [myStats, setMyStats] = useState(null)
  const [types, setTypes] = useState([])
  const [openCreate, setOpenCreate] = useState(false)
  const [newTypeCode, setNewTypeCode] = useState('')
  const [editing, setEditing] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const [statsTick, setStatsTick] = useState(0)
  const user = useAuthStore((s) => s.user)
  useHighlightRow(!loading && rows.length > 0)

  const load = (override = {}) => {
    setLoading(true)
    const params = {
      pageNum: override.pageNum ?? page,
      pageSize: override.pageSize ?? pageSize,
      keyword: override.keyword ?? kw,
      typeCode: override.typeCode ?? typeCode ?? undefined,
      status: override.status ?? status ?? undefined,
    }
    const api = tab === 'todo' ? applyTodoApi : applyPageApi
    api(params)
      .then((r) => {
        setRows(r?.list || [])
        setTotal(r?.total || 0)
      })
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    approvalFlowEnabledApi()
      .then((list) => setTypes(Array.isArray(list) ? list : []))
      .catch(() => setTypes([]))
  }, [])

  useEffect(() => {
    load({ pageNum: 1 })
    applyDashboardApi().then(setStats).catch(() => {})
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab, status, typeCode, pageSize])

  // 个人口径统计：只统计当前登录人发起的申报单（管理员的列表范围更大，不影响这里的个人数字）
  useEffect(() => {
    if (!user) return
    applyPageApi({ pageNum: 1, pageSize: 500 })
      .then((a) => {
        const all = a?.list || []
        // 发起人以申请人姓名为准，避免管理员账号代建的历史单据被误算成管理员本人发起
        const mine = all.filter((x) => {
          const applicant = x.leaderName || x.applicantName
          return applicant ? applicant === user.nickName : x.createdBy === user.userName
        })
        setMyStats({
          mineCount: mine.length,
          minePending: mine.filter((x) => x.statusName === '审批中').length,
          mineBudget: mine.reduce((s, x) => s + (Number(x.budget) || 0), 0),
        })
      })
      .catch(() => {})
  }, [user, statsTick])

  useEffect(() => {
    if (sp.get('new') === '1') {
      // 支持从项目管理/工作台带类型直达新建弹窗，例如 /apply?new=1&type=PROJECT_APPLY
      setNewTypeCode(sp.get('type') || '')
      setEditing(null)
      setOpenCreate(true)
      sp.delete('new')
      sp.delete('type')
      setSp(sp, { replace: true })
    }
    // 详情页点编辑跳转过来时，拉完整详情回填动态表单
    const editId = sp.get('edit')
    if (editId) {
      applyDetailApi(editId)
        .then((d) => {
          setEditing(d)
          setOpenCreate(true)
        })
        .catch(() => {})
        .finally(() => {
          sp.delete('edit')
          setSp(sp, { replace: true })
        })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [locationKey])

  const setTab = (key) => {
    const next = new URLSearchParams(sp)
    if (key === 'todo') next.set('tab', 'todo')
    else next.delete('tab')
    setSp(next, { replace: true })
    setPage(1)
  }

  const openCreateModal = () => {
    setNewTypeCode('')
    setEditing(null)
    setOpenCreate(true)
  }

  const openEditModal = async (row) => {
    try {
      const detail = await applyDetailApi(row.id)
      setNewTypeCode('')
      setEditing(detail)
      setOpenCreate(true)
    } catch {
      /* 请求层已提示 */
    }
  }

  const canEditRow = (r) => {
    if (tab !== 'my') return false
    if (r.status !== 'draft' && r.status !== 'rejected') return false
    return (user?.userId && Number(r.leaderId) === Number(user.userId))
      || (user?.userName && r.createdBy === user.userName)
  }

  const confirmDelete = async () => {
    if (!deleteTarget || deleting) return
    setDeleting(true)
    try {
      await applyDeleteApi(deleteTarget.id)
      toast.success('申报记录已删除')
      setDeleteTarget(null)
      const nextPage = rows.length === 1 && page > 1 ? page - 1 : page
      if (nextPage !== page) setPage(nextPage)
      load({ pageNum: nextPage })
      applyDashboardApi().then(setStats).catch(() => {})
      setStatsTick((t) => t + 1)
    } catch {
      /* 请求层已提示 */
    } finally {
      setDeleting(false)
    }
  }

  const KPIS = [
    { label: '我的申报', value: myStats?.mineCount ?? 0, entity: 'file-check', entityTone: 'blue' },
    { label: '审批中', value: myStats?.minePending ?? 0, entity: 'clock', entityTone: 'blue' },
    { label: '待我处理', value: stats?.todoCount ?? 0, entity: 'approval', entityTone: 'red' },
    { label: '申请金额', value: myStats ? `${(myStats.mineBudget / 10000).toFixed(1)} 万` : '—', entity: 'wallet', entityTone: 'blue' },
  ]

  return (
    <Page>
      <PageHeader
        title="申报记录"
        extra={
          <>
            <ExportButton
              icon={Download}
              variant="default"
              action={() =>
                applyExportTaskApi({
                  typeCode: typeCode || undefined,
                  status: status || undefined,
                  keyword: kw || undefined,
                })
              }
              successText="导出任务已创建，可在 系统管理 → 任务中心 查看进度/下载"
              onCreated={() => navigate('/system/task-center')}
            >
              导出申报
            </ExportButton>
            <Button variant="primary" icon={Plus} onClick={openCreateModal}>
              发起申报
            </Button>
          </>
        }
        tabs={
          <Tabs
            bordered={false}
            items={[
              { key: 'my', label: '我的申报', count: myStats?.mineCount ?? 0 },
              { key: 'todo', label: '待办审批', count: stats?.todoCount },
            ]}
            value={tab}
            onChange={setTab}
          />
        }
      />

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {KPIS.map((k) => (
          <div
            key={k.label}
            className="pm-card flex items-center gap-3 px-4 py-3 transition-colors duration-150 hover:border-brand-300"
          >
            <EntityIcon icon={k.entity} tone={k.entityTone} size={30} radius={6} />
            <div className="min-w-0">
              <p className="truncate text-[13px] leading-5 text-ink-3">{k.label}</p>
              <p className="tnum mt-0.5 truncate text-[22px] font-semibold leading-7 text-ink-1">{k.value}</p>
            </div>
          </div>
        ))}
      </div>

      <Toolbar>
        <Select
          value={typeCode}
          onChange={(v) => { setTypeCode(v || null); setPage(1) }}
          options={types.map((t) => ({ label: t.typeName || t.flowName, value: t.typeCode || t.flowKey }))}
          placeholder="全部类型"
          className="w-[170px]"
        />
        <Select
          value={status}
          onChange={(v) => { setStatus(v); setPage(1) }}
          options={[
            { label: '草稿', value: 'draft' },
            { label: '审批中', value: 'pending' },
            { label: '已通过', value: 'approved' },
            { label: '已驳回', value: 'rejected' },
          ]}
          placeholder="全部状态"
          className="w-[140px]"
        />
        {typeCode && (
          <button type="button" className="pm-tag pm-tag-primary gap-1" onClick={() => { setTypeCode(null); setPage(1) }}>
            {types.find((t) => (t.typeCode || t.flowKey) === typeCode)?.typeName || typeCode}
            <X size={11} />
          </button>
        )}
        <SearchInput
          value={kw}
          onChange={setKw}
          onClear={() => { setKw(''); setPage(1); load({ keyword: '', pageNum: 1 }) }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              setPage(1)
              load({ keyword: kw, pageNum: 1 })
            }
          }}
          placeholder="搜索标题、申报单号、关联项目"
          className="w-[280px]"
        />
        <div className="ml-auto">
          <ColumnSettingsButton
            columns={columnOptions}
            hiddenKeys={columnPrefs.hiddenKeys}
            onToggle={columnPrefs.toggleColumn}
            onReset={columnPrefs.resetColumns}
            isHideable={columnPrefs.isHideable}
          />
        </div>
      </Toolbar>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey="id"
          onRowClick={(r) => navigate(`/apply/${r.id}`)}
          rowClassName={() => 'group'}
          minWidth={1120}
          fixed
          empty={
            <Empty
              text={tab === 'todo' ? '当前没有等你审批的单子' : '还没有申报记录'}
              description={tab === 'my' ? '选择一个审批类型，填写表单后发起申报' : undefined}
              action={
                tab === 'my' ? (
                  <Button variant="primary" size="sm" icon={Plus} onClick={openCreateModal}>
                    发起申报
                  </Button>
                ) : undefined
              }
            />
          }
          columns={[
            {
              key: 'title', title: '标题', width: 250,
              render: (r) => (
                <div className="min-w-0">
                  <p
                    className="truncate font-medium text-ink-1 transition-colors duration-150 group-hover:text-brand-500"
                    title={r.title || r.projectName}
                  >
                    {r.title || r.projectName || '未命名申报'}
                  </p>
                  <p className="mt-0.5 truncate font-mono text-2xs text-ink-3" title={r.applyNo}>{r.applyNo}</p>
                </div>
              ),
            },
            {
              key: 'typeName', title: '类型', width: 128,
              render: (r) => (
                <Tag tone={r.typeCode === 'PROJECT_APPLY' ? 'primary' : 'default'}>
                  {r.typeName || (r.typeCode === 'PROJECT_APPLY' ? '项目申报' : r.typeCode || '—')}
                </Tag>
              ),
            },
            {
              key: 'applicantName', title: '申请人', width: 108,
              render: (r) => (
                <span className="flex items-center gap-2">
                  <Avatar name={r.applicantName} size={24} />
                  <span className="truncate text-[13px] text-ink-2">{r.applicantName}</span>
                </span>
              ),
            },
            {
              key: 'bizProjectName', title: '关联项目', width: 150,
              render: (r) => {
                const text = r.bizProjectName || (r.typeCode === 'PROJECT_APPLY' ? r.projectName : '')
                return <span className="block truncate text-[13px] text-ink-3" title={text || ''}>{text || '—'}</span>
              },
            },
            {
              key: 'budget', title: '金额', width: 100, align: 'right',
              render: (r) => (
                <span className="text-[13px] font-medium text-ink-1">
                  {r.budget !== null && r.budget !== undefined && r.budget !== ''
                    ? `￥${Number(r.budget).toLocaleString()}`
                    : '—'}
                </span>
              ),
            },
            ...(tab === 'todo' ? [{
              key: 'node', title: '当前节点', width: 148,
              render: (r) => (
                <Tag tone={r.status === 'pending' ? 'warning' : 'default'}>
                  {r.nodeName || r.currentNodeName || '—'}
                  {r.multiMode ? ` · ${MULTI_MODE_TEXT[r.multiMode] || ''}` : ''}
                </Tag>
              ),
            }] : []),
            {
              key: 'status', title: '状态', width: 96,
              render: (r) => <ApprovalStatus statusName={r.statusName} />,
            },
            {
              key: 'createdAt', title: tab === 'todo' ? '到达时间' : '创建时间', width: 100,
              render: (r) => <span className="text-[13px] text-ink-4">{fromNow(r.arriveAt || r.createdAt)}</span>,
            },
            {
              key: 'op', title: '', width: 176, align: 'center',
              render: (r) => (
                <span className="inline-flex items-center gap-2">
                  {canEditRow(r) && (
                    <button
                      type="button"
                      className="inline-flex items-center gap-0.5 text-[13px] font-medium text-ink-3 hover:text-brand-500"
                      onClick={(e) => {
                        e.stopPropagation()
                        openEditModal(r)
                      }}
                    >
                      <Pencil size={12} /> 编辑
                    </button>
                  )}
                  {canEditRow(r) && (
                    <button
                      type="button"
                      className="inline-flex items-center gap-0.5 text-[13px] font-medium text-ink-3 hover:text-danger"
                      onClick={(e) => {
                        e.stopPropagation()
                        setDeleteTarget(r)
                      }}
                    >
                      <Trash2 size={12} /> 删除
                    </button>
                  )}
                  <span className="inline-flex items-center gap-0.5 text-[13px] font-medium text-brand-500">
                    {tab === 'todo' ? '审批' : '查看'}
                    <ArrowRight size={13} className="transition-transform duration-150 group-hover:translate-x-0.5" />
                  </span>
                </span>
              ),
            },
          ].filter((c) => !columnPrefs.hiddenKeys.includes(c.key))}
          footer={
            <div className="px-3">
              <Pagination
                total={total}
                page={page}
                pageSize={pageSize}
                onChange={(p) => { setPage(p); load({ pageNum: p }) }}
                onPageSizeChange={(s) => { setPageSize(s); setPage(1) }}
              />
            </div>
          }
        />
      </div>

      <CreateApplyModal
        open={openCreate}
        editing={editing}
        initialTypeCode={newTypeCode}
        types={types}
        onClose={() => { setOpenCreate(false); setEditing(null); setNewTypeCode('') }}
        onDone={(submitted) => {
          setOpenCreate(false)
          setEditing(null)
          setNewTypeCode('')
          load({ pageNum: 1 })
          setStatsTick((t) => t + 1)
          toast.success(submitted ? '已提交审批' : '草稿已保存，可在列表中继续编辑提交')
        }}
      />

      <ConfirmModal
        open={!!deleteTarget}
        onClose={() => !deleting && setDeleteTarget(null)}
        onConfirm={confirmDelete}
        title="删除申报记录"
        content={`确定删除申报记录「${deleteTarget?.title || deleteTarget?.projectName || deleteTarget?.applyNo || ''}」吗？删除后不可恢复。`}
        confirmText="确认删除"
        danger
      />
    </Page>
  )
}

function CreateApplyModal({ open, editing, initialTypeCode = '', types = [], onClose, onDone }) {
  const user = useAuthStore((s) => s.user)
  const [typeCode, setTypeCode] = useState('')
  const [title, setTitle] = useState('')
  const [formData, setFormData] = useState({})
  const [errors, setErrors] = useState({})
  const [err, setErr] = useState('')
  const [saving, setSaving] = useState(false)
  const [projects, setProjects] = useState([])

  const currentType = useMemo(
    () => types.find((t) => (t.typeCode || t.flowKey) === typeCode) || null,
    [types, typeCode]
  )
  const schema = useMemo(() => {
    if (editing) {
      const snapshot = parseSchema(editing.formSchemaSnapshot)
      if (snapshot.length) return snapshot
      return types.find((t) => (t.typeCode || t.flowKey) === editing.typeCode)?.formSchema || []
    }
    return currentType?.formSchema || []
  }, [editing, currentType, types])

  const fileNames = useMemo(() => {
    const map = {}
    ;(editing?.files || []).forEach((f) => {
      if (f.id) map[String(f.id)] = f.fileName
    })
    return map
  }, [editing])

  useEffect(() => {
    if (!open) return
    setErrors({})
    setErr('')
    if (editing) {
      // 编辑草稿：回填类型、标题与动态表单值
      setTypeCode(editing.typeCode || '')
      setTitle(editing.title || '')
      setFormData(editing.formData || {})
    } else {
      // 外部入口可预选审批类型（如去申报新建项目直达 PROJECT_APPLY）
      setTypeCode(initialTypeCode || '')
      setTitle('')
      setFormData({})
    }
    // 关联项目下拉从项目列表动态加载（type=my 与项目页面我的项目口径一致）
    projectListApi({ pageNum: 1, pageSize: 500, type: 'my' })
      .then((res) => setProjects(res?.list || []))
      .catch(() => setProjects([]))
  }, [open, editing, initialTypeCode])

  const handleTypeChange = (nextCode) => {
    setTypeCode(nextCode || '')
    setFormData({})
    setErrors({})
    setErr('')
  }

  // 选择关联项目后自动带出项目名称，金额由用户填写
  const handleFieldChange = (field, value, next) => {
    if (field.optionSource !== 'PROJECT') return
    const project = projects.find((p) => String(p.projectId || p.id) === String(value))
    if (project) {
      setFormData({ ...next, projectName: project.projectName })
    } else {
      setFormData({ ...next, projectName: undefined })
    }
  }

  const submit = async (asDraft = true) => {
    setErr('')
    if (!typeCode) return setErr('请选择审批类型')
    if (!asDraft) {
      const errs = validateDynamicForm(schema, formData)
      setErrors(errs)
      if (Object.keys(errs).length) return setErr('请先补全标红的必填字段')
    } else {
      setErrors({})
    }
    setSaving(true)
    try {
      const id = await applySaveApi({
        id: editing?.id,
        typeCode,
        title: title.trim() || undefined,
        formData,
      })
      if (!asDraft && id) await applySubmitApi(id, {})
      onDone?.(!asDraft)
    } catch (e) {
      setErr(e?.message || '保存失败')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editing ? '编辑申报' : '发起申报'}
      subtitle="先保存草稿可以随时修改，提交后按该类型配置的固定流程逐级审批"
      width={680}
      footer={
        <>
          <Button onClick={onClose}>取消</Button>
          <Button loading={saving} onClick={() => submit(true)}>保存草稿</Button>
          <Button variant="primary" loading={saving} onClick={() => submit(false)}>提交审批</Button>
        </>
      }
    >
      <Field label="审批类型" required labelWidth={92} error={err}>
        <Select
          value={typeCode || null}
          onChange={handleTypeChange}
          options={types.map((t) => ({ label: t.typeName || t.flowName, value: t.typeCode || t.flowKey }))}
          placeholder="请选择审批类型"
          disabled={!!editing}
          clearable={false}
          className="w-[300px]"
        />
      </Field>
      {typeCode && (
        <>
          {typeCode === 'PROJECT_APPLY' && (
            <Field label="项目负责人" labelWidth={92}>
              <Input value={(editing ? editing.leaderName : user?.nickName) || ''} disabled placeholder="当前登录人自动作为项目负责人" />
            </Field>
          )}
          <Field label="标题" labelWidth={92} hint="不填将按类型自动生成标题">
            <Input
              value={title}
              maxLength={200}
              onChange={(e) => setTitle(e.target.value)}
              placeholder={editing ? '留空将重新生成标题' : '选填，例如：2027 年研发专项申报'}
            />
          </Field>
          <div className="mt-4 border-t border-line-1 pt-4">
            <DynamicForm
              schema={schema}
              value={formData}
              onChange={setFormData}
              onFieldChange={handleFieldChange}
              errors={errors}
              projectOptions={projects}
              fileNames={fileNames}
            />
          </div>
        </>
      )}
      {!typeCode && (
        <div className="mt-4 rounded-[6px] border border-dashed border-line-1 px-4 py-6 text-center text-xs text-ink-3">
          选择审批类型后，将加载对应动态表单
        </div>
      )}
    </Modal>
  )
}