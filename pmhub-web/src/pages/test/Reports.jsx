import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Plus, Trash2 } from 'lucide-react'
import {
  Button,
  Checkbox,
  ConfirmModal,
  DataTable,
  Field,
  Input,
  Modal,
  Page,
  PageHeader,
  Pagination,
  SearchInput,
  Select,
  Textarea,
  Toolbar,
  toast,
} from '@/ui'
import { testReportDeleteApi, testReportPageApi, testReportSaveApi, testPlanPageApi, testTemplateListApi } from '@/api/test'
import { projectAllApi } from '@/api/project'
import { PLAN_STATUS, fmtTime, useStageOptions } from './shared.jsx'

const CN_NUM = ['①', '②', '③', '④']

/** 测试（报告）：报告列表 + 新建报告两步向导 */
export default function Reports() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const { labelOf: stageLabel } = useStageOptions()

  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [sort, setSort] = useState('createdTimeDesc')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [deleting, setDeleting] = useState(null)

  const [wizardOpen, setWizardOpen] = useState(false)
  const [step, setStep] = useState(1)
  const [templates, setTemplates] = useState([])
  const [rf, setRf] = useState({ name: '', templateId: '' })
  const [projects, setProjects] = useState([])
  const [projectId, setProjectId] = useState('')
  const [plans, setPlans] = useState([])
  const [planKeyword, setPlanKeyword] = useState('')
  const [planIds, setPlanIds] = useState([])
  const [extra, setExtra] = useState({ testerName: '', startDate: '', endDate: '', summary: '' })
  const [saving, setSaving] = useState(false)

  const load = useCallback(() => {
    setLoading(true)
    testReportPageApi({
      pageNum: page,
      pageSize,
      keyword: applied || undefined,
      sort: sort === 'createdTimeAsc' ? 'createdTimeAsc' : undefined,
    })
      .then((r) => {
        setRows(r?.list || [])
        setTotal(Number(r?.total || 0))
      })
      .catch(() => {
        setRows([])
        setTotal(0)
      })
      .finally(() => setLoading(false))
  }, [page, pageSize, applied, sort])

  useEffect(() => {
    load()
  }, [load])

  const loadTemplates = useCallback(() => {
    return testTemplateListApi()
      .then((r) => {
        const list = Array.isArray(r) ? r : []
        setTemplates(list)
        return list
      })
      .catch(() => {
        setTemplates([])
        return []
      })
  }, [])

  const openWizard = useCallback(async () => {
    setStep(1)
    setRf({ name: '', templateId: '' })
    setPlanIds([])
    setPlanKeyword('')
    setExtra({ testerName: '', startDate: '', endDate: '', summary: '' })
    setWizardOpen(true)
    const list = await loadTemplates()
    const def = list.find((t) => t.isDefault === 1) || list[0]
    if (def) setRf((f) => ({ ...f, templateId: def.id }))
    projectAllApi()
      .then((r) => {
        const arr = (r?.data || r || []).filter((p) => p.projectId || p.id)
        const mapped = arr.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name }))
        setProjects(mapped)
        const first = mapped[0]
        setProjectId(first ? String(first.projectId) : '')
      })
      .catch(() => setProjects([]))
  }, [loadTemplates])

  useEffect(() => {
    if (searchParams.get('new') === '1') {
      openWizard()
      const next = new URLSearchParams(searchParams)
      next.delete('new')
      setSearchParams(next, { replace: true })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (!wizardOpen || !projectId) {
      setPlans([])
      return
    }
    testPlanPageApi({ projectId, pageNum: 1, pageSize: 100 })
      .then((r) => setPlans(r?.list || []))
      .catch(() => setPlans([]))
  }, [wizardOpen, projectId])

  const filteredPlans = useMemo(() => {
    const kw = planKeyword.trim().toLowerCase()
    if (!kw) return plans
    return plans.filter((p) => `${p.name || ''} ${p.ownerNames || p.ownerName || ''}`.toLowerCase().includes(kw))
  }, [plans, planKeyword])

  const nextStep = () => {
    if (!rf.name.trim()) return toast.warning('请填写测试报告名称')
    if (!rf.templateId) return toast.warning('请选择报告模板')
    setStep(2)
  }

  const submit = async () => {
    if (!planIds.length) return toast.warning('请至少选择一个关联测试计划')
    setSaving(true)
    try {
      const id = await testReportSaveApi({
        name: rf.name.trim(),
        templateId: rf.templateId,
        projectId,
        planIds,
        testerName: extra.testerName || undefined,
        startDate: extra.startDate || undefined,
        endDate: extra.endDate || undefined,
        summary: extra.summary || undefined,
      })
      toast.success('测试报告已创建')
      setWizardOpen(false)
      if (id) navigate(`/test/reports/${id}`)
      else load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  const removeReport = async () => {
    if (!deleting) return
    try {
      await testReportDeleteApi(deleting.id)
      toast.success('报告已删除')
      setDeleting(null)
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <Page>
      <PageHeader
        title="测试管理 / 测试"
        description="基于测试计划实时聚合生成测试报告：报告不保存数据快照，每次打开按各计划最新执行结果重新计算。"
        extra={
          <>
            <Button variant="default" onClick={() => navigate('/test/reports/templates')}>
              报告模板
            </Button>
            <Button icon={Plus} onClick={openWizard}>
              新建测试报告
            </Button>
          </>
        }
      />

      <Toolbar>
        <SearchInput
          value={keyword}
          onChange={setKeyword}
          placeholder="搜索报告名称，回车确认"
          className="w-[260px]"
          onClear={() => {
            setApplied('')
            setPage(1)
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              setApplied(keyword.trim())
              setPage(1)
            }
          }}
        />
        <Button size="sm" variant="default" onClick={() => setApplied(keyword.trim())}>
          搜索
        </Button>
        <Select
          className="w-[150px]"
          size="sm"
          value={sort}
          onChange={(v) => {
            setSort(v || 'createdTimeDesc')
            setPage(1)
          }}
          options={[
            { label: '按创建时间（最新）', value: 'createdTimeDesc' },
            { label: '按创建时间（最早）', value: 'createdTimeAsc' },
          ]}
          clearable={false}
        />
        <span className="ml-auto text-xs text-ink-4">
          共 <span className="tabular-nums text-ink-2">{total}</span> 份报告
        </span>
      </Toolbar>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey="id"
          onRowClick={(r) => navigate(`/test/reports/${r.id}`)}
          columns={[
            {
              key: 'name',
              title: '报告名称',
              ellipsis: true,
              render: (r) => (
                <Link to={`/test/reports/${r.id}`} className="font-medium text-ink-1 hover:text-brand-500" onClick={(e) => e.stopPropagation()}>
                  {r.name}
                </Link>
              ),
            },
            { key: 'createdBy', title: '创建人', width: 100, ellipsis: true, render: (r) => <span className="text-ink-3">{r.createdBy || '—'}</span> },
            { key: 'projectName', title: '关联项目', width: 150, ellipsis: true, render: (r) => <span className="text-ink-3">{r.projectName || '—'}</span> },
            {
              key: 'planNames',
              title: '关联测试计划',
              ellipsis: true,
              render: (r) => <span className="text-ink-3">{(r.planNames || []).length ? r.planNames.join('、') : '—'}</span>,
            },
            { key: 'testerName', title: '测试人员', width: 100, ellipsis: true, render: (r) => <span className="text-ink-3">{r.testerName || '—'}</span> },
            { key: 'createdTime', title: '创建时间', width: 150, render: (r) => <span className="tabular-nums text-ink-3">{fmtTime(r.createdTime)}</span> },
            {
              key: 'op',
              title: '操作',
              width: 70,
              align: 'center',
              render: (r) => (
                <button
                  type="button"
                  className="text-ink-4 hover:text-danger"
                  title="删除"
                  onClick={(e) => {
                    e.stopPropagation()
                    setDeleting(r)
                  }}
                >
                  <Trash2 size={14} />
                </button>
              ),
            },
          ]}
          emptyText="还没有测试报告，点右上角「新建测试报告」开始"
          footer={
            <div className="px-3">
              <Pagination
                total={total}
                page={page}
                pageSize={pageSize}
                onChange={setPage}
                onPageSizeChange={(s) => {
                  setPageSize(s)
                  setPage(1)
                }}
              />
            </div>
          }
        />
      </div>

      {/* 新建测试报告两步向导 */}
      <Modal
        open={wizardOpen}
        onClose={() => setWizardOpen(false)}
        title="新建测试报告"
        subtitle={`${CN_NUM[step - 1]} ${step === 1 ? '输入名称和选择模板' : '选择关联测试计划'}`}
        width={760}
        footer={
          step === 1 ? (
            <>
              <Button variant="default" onClick={() => setWizardOpen(false)}>
                取消
              </Button>
              <Button onClick={nextStep}>下一步</Button>
            </>
          ) : (
            <>
              <Button variant="default" onClick={() => setStep(1)}>
                上一步
              </Button>
              <Button loading={saving} onClick={submit}>
                完成
              </Button>
            </>
          )
        }
      >
        {step === 1 && (
          <>
            <Field label="测试报告名称" required labelWidth={104}>
              <Input
                value={rf.name}
                maxLength={200}
                onChange={(e) => setRf((f) => ({ ...f, name: e.target.value }))}
                placeholder="例如：12 月回归测试报告"
                autoFocus
              />
            </Field>
            <div className="mb-1.5 pl-[116px] text-[13px] font-medium text-ink-2">
              <span className="mr-1 text-danger">*</span>选择模板
            </div>
            <div className="flex flex-wrap gap-3 pl-[116px]">
              {templates.map((t) => {
                const active = rf.templateId === t.id
                return (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => setRf((f) => ({ ...f, templateId: t.id }))}
                    className={`w-[188px] rounded-[6px] border p-3 text-left transition-colors ${
                      active ? 'border-brand-500 bg-brand-50' : 'border-line-1 bg-surface-card hover:border-brand-300'
                    }`}
                  >
                    <span className="flex items-center gap-2">
                      <span className={`flex h-4 w-4 items-center justify-center rounded-full border ${active ? 'border-brand-500' : 'border-line-1'}`}>
                        {active && <span className="h-[8px] w-[8px] rounded-full bg-brand-500" />}
                      </span>
                      <span className="truncate text-[13px] font-medium text-ink-1">{t.name}</span>
                      {t.isDefault === 1 && <span className="ml-auto text-2xs text-brand-500">默认</span>}
                    </span>
                    <span className="mt-1.5 block text-xs text-ink-4">共 {Number(t.componentCount || 0)} 个组件</span>
                  </button>
                )
              })}
              <button
                type="button"
                onClick={() => {
                  setWizardOpen(false)
                  navigate('/test/reports/templates')
                }}
                className="flex w-[150px] items-center justify-center gap-1 rounded-[6px] border border-dashed border-line-2 p-3 text-[13px] text-ink-3 hover:border-brand-300 hover:text-brand-500"
              >
                <Plus size={14} /> 去管理报告模板
              </button>
            </div>
            {templates.length === 0 && <p className="mt-2 pl-[116px] text-xs text-ink-4">暂无可用模板，可先到「报告模板」新建模板。</p>}
          </>
        )}

        {step === 2 && (
          <div className="flex gap-4">
            <div className="w-[190px] shrink-0">
              <div className="mb-1.5 text-[13px] font-medium text-ink-2">
                <span className="mr-1 text-danger">*</span>关联项目
              </div>
              <Select
                value={projectId}
                onChange={(v) => {
                  setProjectId(v || '')
                  setPlanIds([])
                }}
                options={projects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
                placeholder="选择项目"
                clearable={false}
              />
              <p className="mt-3 text-2xs leading-5 text-ink-4">报告只会汇总所选项目下、已勾选的测试计划。</p>
            </div>
            <div className="min-w-0 flex-1">
              <div className="mb-1.5 flex items-center justify-between">
                <span className="text-[13px] font-medium text-ink-2">
                  测试计划列表（已选 {planIds.length} 条）
                </span>
                <SearchInput
                  value={planKeyword}
                  onChange={setPlanKeyword}
                  placeholder="搜索计划名称或负责人"
                  className="w-[210px] h-8"
                />
              </div>
              <div className="overflow-hidden rounded-[8px] border border-line-3">
                <DataTable
                  data={filteredPlans}
                  rowKey="id"
                  selectable
                  selectedKeys={planIds}
                  onSelectionChange={setPlanIds}
                  columns={[
                    {
                      key: 'name',
                      title: '计划名称',
                      ellipsis: true,
                      render: (r) => <span className="text-ink-1">{r.name}</span>,
                    },
                    { key: 'owner', title: '负责人', width: 100, ellipsis: true, render: (r) => <span className="text-ink-3">{r.ownerNames || r.ownerName || '—'}</span> },
                    {
                      key: 'status',
                      title: '状态',
                      width: 76,
                      render: (r) => <span className="text-ink-3">{PLAN_STATUS[r.status]?.label || r.status}</span>,
                    },
                    { key: 'stage', title: '阶段', width: 86, render: (r) => <span className="text-ink-3">{stageLabel(r.stage)}</span> },
                  ]}
                  emptyText={projectId ? '该项目下还没有测试计划' : '请先选择关联项目'}
                  footer={
                    filteredPlans.length > 0 ? (
                      <div className="px-3 py-2 text-xs text-ink-4">
                        共 {filteredPlans.length} 个计划，已选 {planIds.length} 个
                      </div>
                    ) : undefined
                  }
                />
              </div>
              <div className="mt-3 rounded-[8px] border border-line-3 p-3">
                <p className="mb-2 text-xs font-medium text-ink-2">补充信息（可选，生成后仍可在详情页修改）</p>
                <div className="grid grid-cols-3 gap-2">
                  <Input
                    value={extra.testerName}
                    onChange={(e) => setExtra((x) => ({ ...x, testerName: e.target.value }))}
                    placeholder="测试人员"
                    className="h-8 text-xs"
                  />
                  <Input type="date" value={extra.startDate} onChange={(e) => setExtra((x) => ({ ...x, startDate: e.target.value }))} className="h-8 text-xs" />
                  <Input type="date" value={extra.endDate} onChange={(e) => setExtra((x) => ({ ...x, endDate: e.target.value }))} className="h-8 text-xs" />
                </div>
                <Textarea
                  rows={2}
                  className="mt-2 text-xs"
                  value={extra.summary}
                  onChange={(e) => setExtra((x) => ({ ...x, summary: e.target.value }))}
                  placeholder="总结（可选）"
                />
              </div>
            </div>
          </div>
        )}
      </Modal>

      <ConfirmModal
        open={!!deleting}
        onClose={() => setDeleting(null)}
        onConfirm={removeReport}
        title="删除测试报告"
        content={`确定删除测试报告「${deleting?.name || ''}」吗？删除后不影响测试计划与用例数据。`}
        danger
        confirmText="删除"
      />
    </Page>
  )
}