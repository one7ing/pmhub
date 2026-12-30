import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { Download, Plus, Trash2 } from 'lucide-react'
import {
  Button,
  Checkbox,
  ConfirmModal,
  DataTable,
  Dropdown,
  Field,
  Modal,
  Page,
  Pagination,
  SearchInput,
  Select,
  Tag,
  Tabs,
  toast,
} from '@/ui'
import {
  testCasePageApi,
  testLibraryListApi,
  testModuleTreeApi,
  testPlanAddCasesApi,
  testPlanCaseBatchApi,
  testPlanDeleteApi,
  testPlanDetailApi,
  testPlanExportCasesApi,
  testPlanPageApi,
  testPlanRemoveCaseApi,
  testPlanStatusApi,
} from '@/api/test'
import { projectAllApi } from '@/api/project'
import { MemberPickerModal } from './components'
import {
  CASE_TYPE,
  CASE_TYPE_OPTIONS,
  EXEC_RESULT_ACTIONS,
  PLAN_STATUS,
  PLAN_STATUS_OPTIONS,
  PRIORITY,
  PRIORITY_OPTIONS,
  RESULT,
  RESULT_ACTIONS,
  DistributionBar,
  ExecProgress,
  fmtDate,
  fmtTime,
  passRateText,
  resultOf,
  useStageOptions,
} from './shared.jsx'

/** 计划详情：计划内用例列表 + 批量执行 + 添加关联用例 + 查看测试报告 */
export default function PlanDetail() {
  const { planId } = useParams()
  const navigate = useNavigate()
  const { labelOf: stageLabel } = useStageOptions()

  const [detail, setDetail] = useState({ plan: {}, cases: [], reports: [], config: null })
  const [loading, setLoading] = useState(false)
  const [moduleFilter, setModuleFilter] = useState('')
  const [priority, setPriority] = useState(null)
  const [resultFilter, setResultFilter] = useState(null)
  const [keyword, setKeyword] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [selected, setSelected] = useState([])

  const [addOpen, setAddOpen] = useState(false)
  const [executorOpen, setExecutorOpen] = useState(false)
  const [confirmRemove, setConfirmRemove] = useState(false)
  const [linkPlanOpen, setLinkPlanOpen] = useState(false)
  const [linkProjects, setLinkProjects] = useState([])
  const [linkProjectId, setLinkProjectId] = useState('')
  const [linkPlans, setLinkPlans] = useState([])
  const [linkTarget, setLinkTarget] = useState('')
  const [linkRunning, setLinkRunning] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [removingId, setRemovingId] = useState(null)

  const load = useCallback(() => {
    if (!planId) return
    setLoading(true)
    testPlanDetailApi(planId)
      .then((r) => setDetail({ plan: r?.plan || {}, cases: r?.cases || [], reports: r?.reports || [], config: r?.config || null }))
      .catch(() => setDetail({ plan: {}, cases: [], reports: [], config: null }))
      .finally(() => setLoading(false))
  }, [planId])

  useEffect(() => {
    setSelected([])
    setModuleFilter('')
    load()
  }, [planId, load])

  const { plan, cases, reports } = detail
  const distribution = useMemo(() => {
    const d = { PASS: 0, FAIL: 0, BLOCKED: 0, SKIPPED: 0, NOT_EXECUTED: 0 }
    cases.forEach((c) => {
      const key = c.result || 'NOT_EXECUTED'
      d[key] = (d[key] || 0) + 1
    })
    return d
  }, [cases])

  const moduleGroups = useMemo(() => {
    const map = new Map()
    cases.forEach((c) => {
      const name = c.moduleName || '未分类'
      map.set(name, (map.get(name) || 0) + 1)
    })
    return [...map.entries()].map(([name, count]) => ({ name, count }))
  }, [cases])

  const filteredCases = useMemo(() => {
    const kw = appliedKeyword.trim().toLowerCase()
    return cases.filter((c) => {
      if (moduleFilter && (c.moduleName || '未分类') !== moduleFilter) return false
      if (priority && c.priority !== priority) return false
      if (resultFilter && (c.result || 'NOT_EXECUTED') !== resultFilter) return false
      if (kw) {
        const hay = `${c.caseNo || ''} ${c.caseTitle || ''} ${c.executorName || ''}`.toLowerCase()
        if (!hay.includes(kw)) return false
      }
      return true
    })
  }, [cases, moduleFilter, priority, resultFilter, appliedKeyword])

  const changeStatus = async (status) => {
    if (!status || status === plan.status) return
    try {
      await testPlanStatusApi(planId, status)
      toast.success('计划状态已更新')
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const doExport = async (planCaseIds) => {
    try {
      await testPlanExportCasesApi({ planId, planCaseIds: planCaseIds?.length ? planCaseIds : undefined })
      toast.success('导出任务已创建，完成后可在任务中心下载')
    } catch {
      /* 请求层已提示 */
    }
  }

  const applyBatchResult = async (result) => {
    if (!selected.length) return
    try {
      const r = await testPlanCaseBatchApi({ planId, planCaseIds: selected, action: 'SET_RESULT', result })
      toast.success(`已更新 ${r?.success || 0} 条用例的执行结果`)
      setSelected([])
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const applyBatchExecutor = async (picked) => {
    const u = picked?.[0]
    if (!u) return
    try {
      const r = await testPlanCaseBatchApi({
        planId,
        planCaseIds: selected,
        action: 'SET_EXECUTOR',
        executorId: Number.isNaN(Number(u.userId)) ? u.userId : Number(u.userId),
        executorName: u.name,
      })
      toast.success(`已更改 ${r?.success || 0} 条用例的执行人`)
      setSelected([])
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const batchRemove = async () => {
    try {
      const r = await testPlanCaseBatchApi({ planId, planCaseIds: selected, action: 'REMOVE' })
      toast.success(`已移出 ${r?.success || 0} 条用例`)
      setSelected([])
      setConfirmRemove(false)
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const removeOne = async (row) => {
    setRemovingId(row.id)
    try {
      await testPlanRemoveCaseApi(row.id)
      toast.success('已移出测试计划')
      setSelected((s) => s.filter((x) => x !== row.id))
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setRemovingId(null)
    }
  }

  const openLinkPlan = () => {
    setLinkTarget('')
    setLinkProjectId(plan.projectId || '')
    setLinkPlans([])
    setLinkPlanOpen(true)
    projectAllApi()
      .then((r) => {
        const list = (r?.data || r || []).filter((p) => p.projectId || p.id)
        setLinkProjects(list.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name })))
      })
      .catch(() => setLinkProjects([]))
    if (plan.projectId) {
      testPlanPageApi({ projectId: plan.projectId, pageNum: 1, pageSize: 100 })
        .then((r) => setLinkPlans((r?.list || []).filter((p) => p.id !== planId)))
        .catch(() => setLinkPlans([]))
    }
  }

  const submitLinkPlan = async () => {
    if (!linkTarget) return toast.warning('请选择目标测试计划')
    setLinkRunning(true)
    try {
      const r = await testPlanCaseBatchApi({ planId, planCaseIds: selected, action: 'LINK_PLAN', targetPlanId: linkTarget })
      toast.success(`已关联：成功 ${r?.success || 0} 条${r?.skipped ? `，跳过 ${r.skipped} 条` : ''}`)
      setLinkPlanOpen(false)
      setSelected([])
    } catch {
      /* 请求层已提示 */
    } finally {
      setLinkRunning(false)
    }
  }

  const deletePlan = async () => {
    try {
      await testPlanDeleteApi(planId)
      toast.success('测试计划已删除')
      navigate('/test/plans')
    } catch {
      /* 请求层已提示 */
    }
  }

  const statusTone = PLAN_STATUS[plan.status]?.tone || 'default'

  return (
    <Page>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2">
          <Link to="/test/plans" className="text-[13px] text-ink-3 hover:text-brand-500">
            测试管理 / 计划
          </Link>
          <span className="text-ink-5">/</span>
          <span className="truncate text-[18px] font-semibold text-ink-0">{plan.name || '测试计划'}</span>
          <Tag tone={statusTone} dot>
            {PLAN_STATUS[plan.status]?.label || '未开始'}
          </Tag>
        </div>
        <Tabs
          bordered={false}
          value="case"
          onChange={(k) => k === 'setting' && navigate(`/test/plans/${planId}/settings/info`)}
          items={[
            { key: 'case', label: '用例' },
            { key: 'setting', label: '测试计划设置' },
          ]}
        />
      </div>

      <div className="pm-card flex flex-wrap items-center gap-3 px-4 py-3">
        <Select
          className="w-[120px]"
          size="sm"
          value={plan.status || 'NOT_STARTED'}
          onChange={changeStatus}
          options={PLAN_STATUS_OPTIONS}
          clearable={false}
        />
        <span className="text-xs text-ink-3">
          负责人：<span className="text-ink-1">{plan.ownerNames || plan.ownerName || '—'}</span>
        </span>
        <span className="text-xs text-ink-3">
          阶段：<span className="text-ink-1">{stageLabel(plan.stage)}</span>
        </span>
        {(plan.startDate || plan.endDate) && (
          <span className="text-xs text-ink-3">
            周期：<span className="tabular-nums text-ink-1">{fmtDate(plan.startDate) || '—'} ~ {fmtDate(plan.endDate) || '—'}</span>
          </span>
        )}
        <span className="text-xs text-ink-3">
          通过率：<span className="font-medium tabular-nums text-ink-1">{passRateText(plan.passRate)}</span>
        </span>
        <ExecProgress executed={Number(plan.caseExecuted || 0)} total={Number(plan.caseTotal || 0)} width={110} />
        <DistributionBar distribution={distribution} width={110} />

        <div className="ml-auto flex flex-wrap items-center gap-2">
          <Dropdown
            align="right"
            button={
              <Button size="sm" variant="default" icon={Download}>
                导出用例
              </Button>
            }
            items={[
              { label: `导出选中用例（${selected.length}）`, disabled: !selected.length, onClick: () => doExport(selected) },
              { label: '导出全部用例', onClick: () => doExport(undefined) },
            ]}
          />
          <Dropdown
            align="right"
            button={<Button size="sm" variant="default">查看测试报告（{reports.length}）</Button>}
            items={[
              ...(reports.length
                ? reports.map((r) => ({ key: r.id, label: r.name, onClick: () => navigate(`/test/reports/${r.id}`) }))
                : [{ label: '暂无已关联的测试报告', disabled: true }]),
              { divider: true },
              { label: '+ 新建测试报告', onClick: () => navigate('/test/reports?new=1') },
            ]}
          />
          <Button size="sm" icon={Plus} onClick={() => setAddOpen(true)}>
            添加关联用例
          </Button>
        </div>
      </div>

      <div className="flex gap-4">
        {/* 左：按模块分组 */}
        <div className="w-[200px] shrink-0">
          <div className="rounded-[6px] border border-line-1 bg-surface-card">
            <div className="border-b border-line-3 px-3 py-2 text-[13px] font-medium text-ink-1">功能模块</div>
            <div className="p-1">
              <button
                type="button"
                onClick={() => setModuleFilter('')}
                className={`flex h-8 w-full items-center justify-between rounded px-2 text-left text-[13px] ${
                  moduleFilter === '' ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
                }`}
              >
                <span>所有用例</span>
                <span className="text-2xs tabular-nums text-ink-4">{cases.length}</span>
              </button>
              <p className="px-2 pb-1 pt-2 text-2xs text-ink-4">来自所有用例库的快照</p>
              {moduleGroups.map((g) => (
                <button
                  key={g.name}
                  type="button"
                  onClick={() => setModuleFilter(g.name)}
                  className={`flex h-8 w-full items-center justify-between rounded px-2 text-left text-[13px] ${
                    moduleFilter === g.name ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
                  }`}
                >
                  <span className="truncate">{g.name}</span>
                  <span className="text-2xs tabular-nums text-ink-4">{g.count}</span>
                </button>
              ))}
              {cases.length === 0 && <p className="px-2 py-3 text-xs text-ink-4">计划内还没有用例</p>}
            </div>
          </div>
        </div>

        <div className="min-w-0 flex-1">
          <div className="pm-card px-4 py-3">
            <div className="flex flex-wrap items-center gap-2">
              {selected.length > 0 ? (
                <div className="flex flex-wrap items-center gap-1.5 rounded-[8px] border border-brand-300 bg-brand-50 px-2 py-1">
                  <span className="text-xs text-brand-600">已选 {selected.length} 条</span>
                  <Button size="xs" variant="default" onClick={() => setExecutorOpen(true)}>
                    更改执行人
                  </Button>
                  <Dropdown
                    button={<Button size="xs" variant="default">更改执行结果</Button>}
                    items={RESULT_ACTIONS.map((k) => ({
                      key: k,
                      label: RESULT[k].label,
                      onClick: () => applyBatchResult(k),
                    }))}
                  />
                  <Dropdown
                    button={<Button size="xs" variant="default">更多</Button>}
                    items={[
                      { label: '关联其他测试计划', onClick: openLinkPlan },
                      { label: '移出计划', danger: true, onClick: () => setConfirmRemove(true) },
                    ]}
                  />
                  <Button size="xs" variant="ghost" onClick={() => setSelected([])}>
                    取消选择
                  </Button>
                </div>
              ) : (
                <span className="text-xs text-ink-4">勾选用例可批量更改执行人 / 执行结果</span>
              )}
              <div className="ml-auto flex flex-wrap items-center gap-2">
                <SearchInput
                  value={keyword}
                  onChange={setKeyword}
                  placeholder="搜索编号、用例名称、执行人，回车确认"
                  className="w-[250px]"
                  onClear={() => setAppliedKeyword('')}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') setAppliedKeyword(keyword.trim())
                  }}
                />
                <Select className="w-[104px]" size="sm" value={priority} onChange={setPriority} options={PRIORITY_OPTIONS} placeholder="优先级" />
                <Select
                  className="w-[108px]"
                  size="sm"
                  value={resultFilter}
                  onChange={setResultFilter}
                  options={RESULT_ACTIONS.map((k) => ({ label: RESULT[k].label, value: k }))}
                  placeholder="执行结果"
                />
              </div>
            </div>
          </div>

          <div className="pm-card mt-3 overflow-hidden">
            <DataTable
              data={filteredCases}
              loading={loading}
              rowKey="id"
              selectable
              selectedKeys={selected}
              onSelectionChange={setSelected}
              onRowClick={(r) => navigate(`/test/plans/${planId}/execute/${r.id}`)}
              columns={[
                { key: 'caseNo', title: '编号', width: 92, render: (r) => <span className="tabular-nums text-ink-3">{r.caseNo || '—'}</span> },
                {
                  key: 'caseTitle',
                  title: '用例名称',
                  ellipsis: true,
                  render: (r) => <span className="text-ink-1">{r.caseTitle}</span>,
                },
                { key: 'priority', title: '优先级', width: 70, render: (r) => <Tag tone={PRIORITY[r.priority]?.tone || 'default'}>{r.priority || '—'}</Tag> },
                { key: 'caseType', title: '类型', width: 62, render: (r) => <span className="text-ink-3">{CASE_TYPE[r.caseType] || '—'}</span> },
                { key: 'moduleName', title: '模块', width: 100, ellipsis: true, render: (r) => <span className="text-ink-3">{r.moduleName || '未分类'}</span> },
                { key: 'executorName', title: '执行人', width: 88, ellipsis: true, render: (r) => <span className="text-ink-2">{r.executorName || '—'}</span> },
                {
                  key: 'result',
                  title: '执行结果',
                  width: 96,
                  render: (r) => {
                    const info = resultOf(r.result)
                    return (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation()
                          navigate(`/test/plans/${planId}/execute/${r.id}`)
                        }}
                      >
                        <Tag tone={info.tone} dot>
                          {info.label}
                        </Tag>
                      </button>
                    )
                  },
                },
                {
                  key: 'executedAt',
                  title: '最后执行时间',
                  width: 138,
                  render: (r) => <span className="text-xs tabular-nums text-ink-4">{r.executedAt ? fmtTime(r.executedAt) : '—'}</span>,
                },
                {
                  key: 'op',
                  title: '操作',
                  width: 64,
                  align: 'center',
                  render: (r) => (
                    <button
                      type="button"
                      className="text-ink-4 hover:text-danger disabled:opacity-40"
                      title="移出计划"
                      disabled={removingId === r.id}
                      onClick={(e) => {
                        e.stopPropagation()
                        removeOne(r)
                      }}
                    >
                      <Trash2 size={14} />
                    </button>
                  ),
                },
              ]}
              emptyText={cases.length === 0 ? '计划内还没有用例，点右上角「添加关联用例」开始' : '当前筛选条件下没有用例'}
              footer={
                <div className="px-4 py-2 text-xs text-ink-4">
                  共 {filteredCases.length} 条用例{selected.length > 0 ? `，已选择 ${selected.length} 条` : ''}
                </div>
              }
            />
          </div>
        </div>
      </div>

      {/* 添加关联用例 */}
      <AddCasesModal
        open={addOpen}
        onClose={() => setAddOpen(false)}
        planId={planId}
        onAdded={(r) => {
          toast.success(`添加完成：成功 ${r?.added || 0} 条${r?.skipped ? `，跳过 ${r.skipped} 条（已存在于计划中）` : ''}`)
          load()
        }}
      />

      <MemberPickerModal
        open={executorOpen}
        multiple={false}
        title="更改执行人"
        onClose={() => setExecutorOpen(false)}
        onConfirm={applyBatchExecutor}
      />

      <ConfirmModal
        open={confirmRemove}
        onClose={() => setConfirmRemove(false)}
        onConfirm={batchRemove}
        title="移出测试计划"
        content={`确定将选中的 ${selected.length} 条用例移出当前计划吗？移出后执行记录一并删除，不影响用例库中的用例。`}
        danger
        confirmText="移出"
      />

      <Modal
        open={linkPlanOpen}
        onClose={() => setLinkPlanOpen(false)}
        title="关联其他测试计划"
        width={460}
        footer={
          <>
            <Button variant="default" onClick={() => setLinkPlanOpen(false)}>
              取消
            </Button>
            <Button loading={linkRunning} onClick={submitLinkPlan}>
              确定
            </Button>
          </>
        }
      >
        <Field label="所属项目" required labelWidth={84}>
          <Select
            value={linkProjectId}
            onChange={(v) => {
              setLinkProjectId(v || '')
              setLinkTarget('')
              if (!v) return
              testPlanPageApi({ projectId: v, pageNum: 1, pageSize: 100 })
                .then((r) => setLinkPlans((r?.list || []).filter((p) => p.id !== planId)))
                .catch(() => setLinkPlans([]))
            }}
            options={linkProjects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
            placeholder="选择项目"
            clearable={false}
          />
        </Field>
        <Field label="目标计划" required labelWidth={84}>
          <Select
            value={linkTarget}
            onChange={setLinkTarget}
            options={linkPlans.map((p) => ({ label: p.name, value: p.id }))}
            placeholder={linkPlans.length ? '选择测试计划' : '该项目下暂无其他测试计划'}
            clearable={false}
          />
        </Field>
        <p className="pl-[96px] text-2xs leading-5 text-ink-4">将选中的 {selected.length} 条用例复制快照到目标计划，目标计划中已存在的用例会自动跳过。</p>
      </Modal>

      <ConfirmModal
        open={deleteOpen}
        onClose={() => setDeleteOpen(false)}
        onConfirm={deletePlan}
        title="删除测试计划"
        content="确定删除该测试计划吗？计划内的执行记录会一并删除，不影响用例库与已生成的测试报告。"
        danger
        confirmText="删除"
      />

      </Page>
  )
}

/** 添加关联用例弹窗：跨用例库 / 模块选择用例 */
function AddCasesModal({ open, onClose, planId, onAdded }) {
  const [libraries, setLibraries] = useState([])
  const [libId, setLibId] = useState('')
  const [modules, setModules] = useState([])
  const [moduleId, setModuleId] = useState(null)
  const [includeSub, setIncludeSub] = useState(true)
  const [priority, setPriority] = useState(null)
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [selectedCases, setSelectedCases] = useState({})
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    if (!open) return
    setSelectedCases({})
    setModuleId(null)
    setKeyword('')
    setApplied('')
    setPriority(null)
    setPage(1)
    testLibraryListApi()
      .then((r) => {
        const list = Array.isArray(r) ? r : []
        setLibraries(list)
        setLibId(list[0]?.id || '')
      })
      .catch(() => setLibraries([]))
  }, [open])

  useEffect(() => {
    if (!open || !libId) return
    setModuleId(null)
    testModuleTreeApi(libId)
      .then((r) => setModules(r?.modules || []))
      .catch(() => setModules([]))
  }, [open, libId])

  useEffect(() => {
    if (!open || !libId) return
    setLoading(true)
    testCasePageApi({
      pageNum: page,
      pageSize,
      libraryId: libId,
      moduleId: moduleId || undefined,
      includeSub: includeSub ? true : undefined,
      priority: priority || undefined,
      keyword: applied || undefined,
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
  }, [open, libId, moduleId, includeSub, priority, applied, page, pageSize])

  const flat = useMemo(() => {
    const out = []
    const walk = (nodes, depth) => {
      ;(nodes || []).forEach((n) => {
        out.push({ ...n, depth })
        walk(n.children, depth + 1)
      })
    }
    walk(modules, 0)
    return out
  }, [modules])

  const selectedIds = Object.keys(selectedCases)
  const toggle = (row) => {
    setSelectedCases((m) => {
      const next = { ...m }
      if (next[row.id]) delete next[row.id]
      else next[row.id] = { id: row.id, caseNo: row.caseNo, title: row.title }
      return next
    })
  }

  const submit = async () => {
    if (!selectedIds.length) return toast.warning('请先选择要添加的用例')
    setSubmitting(true)
    try {
      const r = await testPlanAddCasesApi({ planId, caseIds: selectedIds })
      onAdded?.(r)
      onClose?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`添加关联用例（已选 ${selectedIds.length} 条）`}
      width={960}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button loading={submitting} onClick={submit}>
            确定{selectedIds.length ? `(${selectedIds.length})` : ''}
          </Button>
        </>
      }
    >
      <div className="flex gap-4">
        <div className="w-[200px] shrink-0">
          <Select
            className="mb-2"
            size="sm"
            value={libId}
            onChange={(v) => v && setLibId(v)}
            options={libraries.map((l) => ({ label: l.name, value: l.id }))}
            placeholder="选择用例库"
            clearable={false}
          />
          <div className="max-h-[380px] overflow-y-auto rounded-[8px] border border-line-3 p-1">
            <button
              type="button"
              onClick={() => {
                setModuleId(null)
                setPage(1)
              }}
              className={`flex h-8 w-full items-center justify-between rounded px-2 text-left text-[13px] ${
                moduleId === null ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
              }`}
            >
              <span>全部用例</span>
            </button>
            {flat.map((m) => (
              <button
                key={m.id}
                type="button"
                onClick={() => {
                  setModuleId(m.id)
                  setPage(1)
                }}
                style={{ paddingLeft: 8 + m.depth * 12 }}
                className={`flex h-8 w-full items-center justify-between rounded pr-2 text-left text-[13px] ${
                  moduleId === m.id ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
                }`}
              >
                <span className="truncate">{m.name}</span>
                <span className="text-2xs tabular-nums text-ink-4">{Number(m.caseCount || 0)}</span>
              </button>
            ))}
          </div>
        </div>

        <div className="min-w-0 flex-1">
          <div className="mb-2 flex flex-wrap items-center gap-2">
            <SearchInput
              value={keyword}
              onChange={setKeyword}
              placeholder="搜索用例编号或名称，回车确认"
              className="w-[230px]"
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
            <Select
              className="w-[116px]"
              size="sm"
              value={priority}
              onChange={(v) => {
                setPriority(v)
                setPage(1)
              }}
              options={PRIORITY_OPTIONS}
              placeholder="全部优先级"
            />
            <Checkbox
              checked={includeSub}
              onChange={(v) => {
                setIncludeSub(v)
                setPage(1)
              }}
              label="含子模块"
            />
          </div>
          <div className="overflow-hidden rounded-[8px] border border-line-3">
            <DataTable
              data={rows}
              loading={loading}
              rowKey="id"
              columns={[
                {
                  key: 'pick',
                  title: '',
                  width: 40,
                  render: (r) => (
                    <Checkbox
                      checked={!!selectedCases[r.id]}
                      onChange={() => toggle(r)}
                    />
                  ),
                },
                { key: 'caseNo', title: '编号', width: 84, render: (r) => <span className="tabular-nums text-ink-3">{r.caseNo}</span> },
                {
                  key: 'title',
                  title: '用例名称',
                  ellipsis: true,
                  render: (r) => (
                    <button type="button" className="truncate text-left text-ink-1 hover:text-brand-500" onClick={() => toggle(r)}>
                      {r.title}
                    </button>
                  ),
                },
                { key: 'priority', title: '优先级', width: 64, render: (r) => <Tag tone={PRIORITY[r.priority]?.tone || 'default'}>{r.priority || '—'}</Tag> },
                { key: 'caseType', title: '类型', width: 58, render: (r) => <span className="text-ink-3">{CASE_TYPE[r.caseType] || '—'}</span> },
                { key: 'moduleName', title: '模块', width: 96, ellipsis: true, render: (r) => <span className="text-ink-3">{r.moduleName || '未分类'}</span> },
              ]}
              emptyText="该用例库下没有符合条件的用例"
              footer={
                <div className="px-3">
                  <Pagination
                    total={total}
                    page={page}
                    pageSize={pageSize}
                    pageSizes={[10, 20, 50]}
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
        </div>
      </div>
    </Modal>
  )
}