import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, Check, ChevronLeft, ChevronRight, Link2, Plus, Save } from 'lucide-react'
import {
  Button,
  ConfirmModal,
  Field,
  Input,
  Modal,
  Page,
  Select,
  Tag,
  Tabs,
  Textarea,
  toast,
} from '@/ui'
import {
  testCaseDetailApi,
  testPlanCaseDetailApi,
  testPlanDefectCreateApi,
  testPlanDetailApi,
  testPlanExecuteApi,
  testPlanWorkItemAddApi,
  testPlanWorkItemRemoveApi,
} from '@/api/test'
import { MemberPickerModal, RichTextView, WorkItemPickerModal } from './components'
import {
  CASE_TYPE,
  EXEC_RESULT_ACTIONS,
  PRIORITY,
  RESULT,
  RESULT_ACTIONS,
  WORK_ITEM_PRIORITY_OPTIONS,
  fmtTime,
  workItemPriorityName,
  workItemStatusName,
} from './shared.jsx'

/** 用例执行页：按步骤执行 + 执行结果 / 备注 / 关联缺陷 */
export default function Execute() {
  const { planId, planCaseId } = useParams()
  const navigate = useNavigate()

  const [detail, setDetail] = useState(null)
  const [caseInfo, setCaseInfo] = useState(null)
  const [siblings, setSiblings] = useState([])
  const [loading, setLoading] = useState(false)
  const [tab, setTab] = useState('exec')
  const [form, setForm] = useState({ result: '', resultRemark: '', steps: [] })
  const [dirty, setDirty] = useState(false)
  const [saving, setSaving] = useState(false)

  const [workPickerOpen, setWorkPickerOpen] = useState(false)
  const [defectOpen, setDefectOpen] = useState(false)
  const [defectForm, setDefectForm] = useState({ title: '', priority: 2, assignTo: null, assignName: '', description: '' })
  const [savingDefect, setSavingDefect] = useState(false)
  const [memberOpen, setMemberOpen] = useState(false)
  const [leaveTarget, setLeaveTarget] = useState(null)

  const loadSiblings = useCallback(() => {
    testPlanDetailApi(planId)
      .then((r) => setSiblings(r?.cases || []))
      .catch(() => setSiblings([]))
  }, [planId])

  const load = useCallback(() => {
    if (!planCaseId) return
    setLoading(true)
    testPlanCaseDetailApi(planCaseId)
      .then((r) => {
        const pc = r?.planCase || {}
        setDetail({ ...r, planCase: pc })
        const steps = (pc.steps || []).map((s) => ({
          actual: s.actual || '',
          result: s.result || '',
        }))
        setForm({
          result: pc.result && pc.result !== 'NOT_EXECUTED' ? pc.result : '',
          resultRemark: pc.resultRemark || '',
          steps,
        })
        setDirty(false)
        setTab('exec')
        if (pc.caseId) {
          testCaseDetailApi(pc.caseId)
            .then((c) => setCaseInfo(c || null))
            .catch(() => setCaseInfo(null))
        } else {
          setCaseInfo(null)
        }
      })
      .catch(() => setDetail(null))
      .finally(() => setLoading(false))
  }, [planCaseId])

  useEffect(() => {
    load()
    loadSiblings()
  }, [load, loadSiblings])

  const pc = detail?.planCase || {}
  const plan = detail?.plan || {}
  const matrix = detail?.config || {}
  const resultLinks = detail?.resultLinks || []
  const caseLinks = detail?.caseLinks || []
  const steps = pc.steps || []
  const currentMatrix = form.result ? matrix[form.result] || {} : {}

  const currentIndex = siblings.findIndex((s) => s.id === planCaseId)
  const prevId = detail?.prevId || null
  const nextId = detail?.nextId || null

  const go = (target) => {
    if (!target) return
    const url = `/test/plans/${planId}/execute/${target}`
    if (dirty) setLeaveTarget(url)
    else navigate(url)
  }

  const patchForm = (patch) => {
    setForm((f) => ({ ...f, ...patch }))
    setDirty(true)
  }

  const patchStep = (index, patch) => {
    setForm((f) => ({
      ...f,
      steps: f.steps.map((s, i) => (i === index ? { ...s, ...patch } : s)),
    }))
    setDirty(true)
  }

  const save = async (andNext = false) => {
    if (!form.result) return toast.warning('请选择执行结果')
    if (form.result === 'FAIL' && currentMatrix.remark && !form.resultRemark.trim()) {
      return toast.warning('失败时请填写执行结果备注')
    }
    if (form.result === 'BLOCKED' && currentMatrix.remark && !form.resultRemark.trim()) {
      return toast.warning('阻塞时请填写执行结果备注')
    }
    setSaving(true)
    try {
      const payloadSteps = steps.map((s, i) => ({
        stepNo: i + 1,
        actual: form.steps[i]?.actual || '',
        result: form.steps[i]?.result || undefined,
      }))
      const resp = await testPlanExecuteApi({
        planCaseId,
        result: form.result,
        resultRemark: form.resultRemark.trim(),
        steps: payloadSteps,
      })
      setDirty(false)
      const fresh = resp?.planCase
      if (fresh) {
        setDetail((d) => ({ ...d, planCase: { ...d.planCase, ...fresh } }))
        setForm({
          result: fresh.result && fresh.result !== 'NOT_EXECUTED' ? fresh.result : '',
          resultRemark: fresh.resultRemark || '',
          steps: (fresh.steps || []).map((s) => ({ actual: s.actual || '', result: s.result || '' })),
        })
      }
      if (andNext) {
        if (nextId) {
          toast.success('已保存，进入下一条用例')
          navigate(`/test/plans/${planId}/execute/${nextId}`)
        } else {
          toast.success('已保存，当前已是最后一条用例')
        }
      } else {
        toast.success('执行结果已保存')
      }
    } catch {
      /* 请求层已提示具体缺失项 */
    } finally {
      setSaving(false)
    }
  }

  const removeLink = async (linkId) => {
    try {
      await testPlanWorkItemRemoveApi(linkId)
      toast.success('已解除关联')
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const submitDefect = async () => {
    if (!defectForm.title.trim()) return toast.warning('请填写缺陷标题')
    setSavingDefect(true)
    try {
      const created = await testPlanDefectCreateApi({
        planCaseId,
        title: defectForm.title.trim(),
        priority: Number(defectForm.priority),
        assignTo: defectForm.assignTo || undefined,
        description: defectForm.description || '',
      })
      toast.success(`缺陷 ${created?.identifier || ''} 已创建并关联`)
      setDefectOpen(false)
      setDefectForm({ title: '', priority: 2, assignTo: null, assignName: '', description: '' })
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingDefect(false)
    }
  }

  const resultHint = useMemo(() => {
    if (!form.result) return ''
    const m = matrix[form.result] || {}
    const parts = []
    if (m.stepActual) parts.push('步骤实际结果')
    if (m.remark) parts.push('执行结果备注')
    if (m.needDefect) parts.push('至少关联 1 个缺陷')
    return parts.length ? `${RESULT[form.result]?.label}时必填：${parts.join('、')}` : ''
  }, [form.result, matrix])

  const statusBadge = (value) => {
    const info = RESULT[value] || RESULT.NOT_EXECUTED
    return (
      <Tag tone={info.tone} dot>
        {info.label}
      </Tag>
    )
  }

  if (!loading && !detail) {
    return (
      <Page>
        <div className="py-16 text-center text-sm text-ink-3">用例不存在或没有查看权限</div>
      </Page>
    )
  }

  return (
    <Page width="1440px">
      {/* 顶部操作栏 */}
      <div className="flex flex-wrap items-center gap-3">
        <Button
          size="sm"
          variant="default"
          icon={ArrowLeft}
          onClick={() => (dirty ? setLeaveTarget(`/test/plans/${planId}`) : navigate(`/test/plans/${planId}`))}
        >
          返回
        </Button>
        <span className="min-w-0 truncate text-[13px] text-ink-3">
          所在测试计划：<span className="font-medium text-ink-1">{plan.name || '—'}</span>
        </span>
        <div className="ml-2 flex items-center gap-1">
          <button
            type="button"
            disabled={!prevId}
            className="flex h-7 items-center gap-0.5 rounded-[6px] px-2 text-xs text-ink-2 hover:bg-surface-hover disabled:cursor-not-allowed disabled:text-ink-5"
            onClick={() => go(prevId)}
          >
            <ChevronLeft size={14} /> 上一条
          </button>
          <span className="px-1 text-xs tabular-nums text-ink-3">
            {currentIndex >= 0 ? currentIndex + 1 : 1} / {siblings.length || 1}
          </span>
          <button
            type="button"
            disabled={!nextId}
            className="flex h-7 items-center gap-0.5 rounded-[6px] px-2 text-xs text-ink-2 hover:bg-surface-hover disabled:cursor-not-allowed disabled:text-ink-5"
            onClick={() => go(nextId)}
          >
            下一条 <ChevronRight size={14} />
          </button>
        </div>
        {dirty && <Tag tone="warning">有未保存的修改</Tag>}
        <div className="ml-auto flex items-center gap-2">
          <Button size="sm" variant="default" icon={Save} loading={saving} onClick={() => save(false)}>
            保存
          </Button>
          <Button size="sm" icon={Check} loading={saving} onClick={() => save(true)}>
            保存并下一条
          </Button>
        </div>
      </div>

      <div className="flex items-start gap-4">
        {/* 左：用例执行 */}
        <div className="min-w-0 flex-1">
          <div className="pm-card overflow-hidden">
            <div className="border-b border-line-3 px-5 py-4">
              <div className="flex flex-wrap items-center gap-2">
                <span className="text-[13px] font-semibold tabular-nums text-brand-600">{pc.caseNo}</span>
                <h2 className="min-w-0 flex-1 break-words text-[18px] font-semibold leading-7 text-ink-0">{pc.caseTitle}</h2>
              </div>
              <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-3">
                <span className="inline-flex items-center gap-1">
                  优先级 <Tag tone={PRIORITY[pc.priority]?.tone || 'default'}>{pc.priority || '—'}</Tag>
                </span>
                <span>类型：{CASE_TYPE[pc.caseType] || '—'}</span>
                <span>执行人：{pc.executorName || '—'}</span>
                <span>所属模块：{pc.moduleName || '未分类'}</span>
                {pc.executedAt && <span>最后执行：{fmtTime(pc.executedAt, true)}</span>}
              </div>
            </div>

            <Tabs
              className="px-5"
              value={tab}
              onChange={setTab}
              items={[
                { key: 'exec', label: '用例执行' },
                { key: 'resultLinks', label: '执行结果关联工作项', count: resultLinks.length },
                { key: 'caseLinks', label: '用例关联工作项', count: caseLinks.length },
              ]}
            />

            {tab === 'exec' && (
              <div className="space-y-4 px-5 py-4">
                <div>
                  <p className="mb-1.5 text-[13px] font-semibold text-ink-1">前置条件</p>
                  <p className="whitespace-pre-wrap text-[13px] leading-6 text-ink-2">
                    {caseInfo?.precondition || (caseInfo === null ? '—' : '无')}
                  </p>
                </div>

                <div>
                  <div className="mb-2 flex items-center justify-between">
                    <p className="text-[13px] font-semibold text-ink-1">
                      按步骤执行（{steps.length}）
                      {currentMatrix.stepActual && <span className="ml-1 text-danger">*</span>}
                    </p>
                    {currentMatrix.stepActual && <span className="text-2xs text-ink-4">当前执行结果要求填写每一步的实际结果</span>}
                  </div>
                  {steps.length === 0 ? (
                    <p className="rounded-[8px] border border-dashed border-line-2 px-4 py-6 text-center text-xs text-ink-4">这条用例没有步骤，直接选择执行结果并保存即可</p>
                  ) : (
                    <div className="overflow-hidden rounded-[8px] border border-line-1">
                      <div className="hidden grid-cols-[28px_1fr_1fr_1fr_108px] gap-2 border-b border-line-3 bg-surface-subtle px-2 py-1.5 text-xs text-ink-3 md:grid">
                        <span className="text-center">#</span>
                        <span>步骤描述</span>
                        <span>预期结果</span>
                        <span>实际结果{currentMatrix.stepActual && <span className="text-danger"> *</span>}</span>
                        <span>步骤结果</span>
                      </div>
                      {steps.map((s, i) => (
                        <div key={i} className="grid grid-cols-1 gap-2 border-b border-line-3 px-2 py-2 last:border-b-0 md:grid-cols-[28px_1fr_1fr_1fr_108px] md:items-start">
                          <span className="pt-1.5 text-center text-xs tabular-nums text-ink-4">{i + 1}</span>
                          <span className="whitespace-pre-wrap break-words pt-1.5 text-[13px] leading-5 text-ink-2">{s.action || '—'}</span>
                          <span className="whitespace-pre-wrap break-words pt-1.5 text-[13px] leading-5 text-ink-3">{s.expected || '—'}</span>
                          <Textarea
                            rows={1}
                            maxLength={1000}
                            value={form.steps[i]?.actual || ''}
                            onChange={(e) => patchStep(i, { actual: e.target.value })}
                            placeholder="填写实际结果"
                            className="min-h-[34px] py-1.5 text-xs"
                          />
                          <Select
                            size="sm"
                            value={form.steps[i]?.result || ''}
                            onChange={(v) => patchStep(i, { result: v || '' })}
                            options={EXEC_RESULT_ACTIONS.map((k) => ({ label: RESULT[k].label, value: k }))}
                            placeholder="步骤结果"
                          />
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div>
                  <p className="mb-1.5 text-[13px] font-semibold text-ink-1">备注</p>
                  <RichTextView html={caseInfo?.remark || pc.remark} emptyText="暂无备注" />
                </div>
              </div>
            )}

            {tab === 'resultLinks' && (
              <div className="space-y-3 px-5 py-4">
                <div className="flex items-center justify-between">
                  <p className="text-[13px] text-ink-3">本次执行结果关联的工作项与缺陷；缺陷既可以从已有工作项选择，也可以直接新建。</p>
                  <div className="flex items-center gap-2">
                    <Button size="sm" variant="default" icon={Link2} onClick={() => setWorkPickerOpen(true)}>
                      关联已有
                    </Button>
                    <Button size="sm" variant="danger" icon={Plus} onClick={() => setDefectOpen(true)}>
                      提缺陷
                    </Button>
                  </div>
                </div>
                {resultLinks.length === 0 ? (
                  <div className="rounded-[8px] border border-dashed border-line-2 px-4 py-10 text-center text-xs text-ink-4">
                    还没有关联工作项{currentMatrix.needDefect && form.result ? '；当前执行结果要求至少关联 1 个缺陷' : ''}
                  </div>
                ) : (
                  <div className="space-y-1.5">
                    {resultLinks.map((w) => (
                      <div key={w.linkId || w.workItemId} className="flex flex-wrap items-center gap-2 rounded-[8px] border border-line-3 px-3 py-2 text-[13px]">
                        <span className="shrink-0 tabular-nums text-ink-3">{w.identifier || '—'}</span>
                        <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
                        <Tag tone={w.workItemType === 'BUG' ? 'danger' : w.workItemType === 'REQUIREMENT' ? 'primary' : 'info'}>
                          {w.workItemTypeName || w.workItemType}
                        </Tag>
                        <span className="text-xs text-ink-3">{workItemStatusName(w.status)}</span>
                        <span className="text-xs text-ink-4">优先级 {workItemPriorityName(w.taskPriority)}</span>
                        <button type="button" className="text-xs text-ink-4 hover:text-danger" onClick={() => removeLink(w.linkId)}>
                          解除关联
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {tab === 'caseLinks' && (
              <div className="space-y-3 px-5 py-4">
                <p className="text-[13px] text-ink-3">在用例库中维护的用例关联工作项，这里只读展示。</p>
                {caseLinks.length === 0 ? (
                  <div className="rounded-[8px] border border-dashed border-line-2 px-4 py-10 text-center text-xs text-ink-4">用例本身没有关联工作项</div>
                ) : (
                  <div className="space-y-1.5">
                    {caseLinks.map((w) => (
                      <div key={w.linkId || w.workItemId} className="flex flex-wrap items-center gap-2 rounded-[8px] border border-line-3 px-3 py-2 text-[13px]">
                        <span className="shrink-0 tabular-nums text-ink-3">{w.identifier || '—'}</span>
                        <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
                        <Tag tone={w.workItemType === 'BUG' ? 'danger' : w.workItemType === 'REQUIREMENT' ? 'primary' : 'info'}>
                          {w.workItemTypeName || w.workItemType}
                        </Tag>
                        <span className="text-xs text-ink-3">{workItemStatusName(w.status)}</span>
                        <span className="text-xs text-ink-4">优先级 {workItemPriorityName(w.taskPriority)}</span>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>

        {/* 右：执行面板 */}
        <div className="w-[330px] shrink-0">
          <div className="pm-card sticky top-4 space-y-4 p-4">
            <div>
              <p className="mb-2 text-[13px] font-semibold text-ink-1">执行结果</p>
              <div className="grid grid-cols-4 gap-1.5">
                {EXEC_RESULT_ACTIONS.map((k) => {
                  const info = RESULT[k]
                  const active = form.result === k
                  const activeCls = {
                    PASS: 'border-success bg-success/10 text-success',
                    FAIL: 'border-danger bg-danger/10 text-danger',
                    BLOCKED: 'border-warning bg-warning/10 text-warning',
                    SKIPPED: 'border-ink-3 bg-surface-hover text-ink-1',
                  }[k]
                  return (
                    <button
                      key={k}
                      type="button"
                      onClick={() => patchForm({ result: k })}
                      className={`h-9 rounded-[8px] border text-[13px] transition-colors ${
                        active ? `font-semibold ${activeCls}` : 'border-line-1 bg-surface-card text-ink-2 hover:border-brand-300'
                      }`}
                    >
                      {info.label}
                    </button>
                  )
                })}
              </div>
              {form.result && (
                <button
                  type="button"
                  className="mt-1.5 text-2xs text-ink-4 hover:text-ink-2"
                  onClick={() => patchForm({ result: '', resultRemark: form.resultRemark })}
                >
                  清除已选结果
                </button>
              )}
              {resultHint && <p className="mt-2 rounded-[6px] bg-warning/10 px-2 py-1.5 text-2xs leading-5 text-warning">{resultHint}</p>}
              {pc.result && pc.result !== 'NOT_EXECUTED' && (
                <p className="mt-2 flex items-center gap-2 text-xs text-ink-3">
                  上次结果：{statusBadge(pc.result)}
                  <span className="tabular-nums text-ink-4">{fmtTime(pc.executedAt, true)}</span>
                </p>
              )}
            </div>

            <div>
              <p className="mb-1.5 text-[13px] font-semibold text-ink-1">
                执行结果备注{currentMatrix.remark && <span className="ml-0.5 text-danger">*</span>}
              </p>
              <Textarea
                rows={5}
                maxLength={2000}
                value={form.resultRemark}
                onChange={(e) => patchForm({ resultRemark: e.target.value })}
                placeholder="补充执行说明、失败原因或阻塞原因…"
              />
            </div>

            <div>
              <p className="mb-1.5 text-[13px] font-semibold text-ink-1">
                关联缺陷 / 工作项
                {currentMatrix.needDefect && <span className="ml-0.5 text-danger">*</span>}
                <span className="ml-1 text-xs font-normal text-ink-4">（{resultLinks.length}）</span>
              </p>
              {resultLinks.length === 0 ? (
                <p className="mb-2 text-xs text-ink-4">暂未关联</p>
              ) : (
                <div className="mb-2 space-y-1">
                  {resultLinks.map((w) => (
                    <div key={w.linkId || w.workItemId} className="flex items-center gap-1.5 rounded-[6px] bg-surface-subtle px-2 py-1.5 text-xs">
                      <span className="shrink-0 tabular-nums text-ink-3">{w.identifier}</span>
                      <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
                      <span className="shrink-0 text-ink-4">{w.workItemTypeName}</span>
                      <button type="button" className="shrink-0 text-ink-4 hover:text-danger" title="解除关联" onClick={() => removeLink(w.linkId)}>
                        ×
                      </button>
                    </div>
                  ))}
                </div>
              )}
              <div className="flex items-center gap-2">
                <Button size="sm" variant="default" icon={Link2} onClick={() => setWorkPickerOpen(true)}>
                  关联已有
                </Button>
                <Button size="sm" variant="danger" icon={Plus} onClick={() => setDefectOpen(true)}>
                  提缺陷
                </Button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <WorkItemPickerModal
        open={workPickerOpen}
        title="关联已有工作项 / 缺陷"
        projectId={plan.projectId || ''}
        selected={resultLinks}
        onClose={() => setWorkPickerOpen(false)}
        onConfirm={async (list) => {
          const ids = list.map((w) => String(w.workItemId))
          if (!ids.length) return
          try {
            await testPlanWorkItemAddApi({ planCaseId, workItemIds: ids })
            toast.success('关联成功')
            load()
          } catch {
            /* 请求层已提示 */
          }
        }}
      />

      <Modal
        open={defectOpen}
        onClose={() => setDefectOpen(false)}
        title="提缺陷"
        subtitle="将在测试计划关联的项目中新建缺陷工作项，并关联到当前执行结果"
        width={520}
        footer={
          <>
            <Button variant="default" onClick={() => setDefectOpen(false)}>
              取消
            </Button>
            <Button variant="danger" loading={savingDefect} onClick={submitDefect}>
              确定
            </Button>
          </>
        }
      >
        <Field label="缺陷标题" required labelWidth={80}>
          <Input
            value={defectForm.title}
            maxLength={200}
            onChange={(e) => setDefectForm((f) => ({ ...f, title: e.target.value }))}
            placeholder="例如：登录接口返回 500"
          />
        </Field>
        <Field label="优先级" required labelWidth={80}>
          <Select
            value={defectForm.priority}
            onChange={(v) => setDefectForm((f) => ({ ...f, priority: v ?? 2 }))}
            options={WORK_ITEM_PRIORITY_OPTIONS}
            clearable={false}
          />
        </Field>
        <Field label="处理人" labelWidth={80}>
          <div className="flex items-center gap-2">
            <button
              type="button"
              className="flex h-[38px] flex-1 items-center justify-between rounded-[8px] border border-line-1 px-3 text-left text-[13px] text-ink-1 hover:border-brand-300"
              onClick={() => setMemberOpen(true)}
            >
              <span className={defectForm.assignName ? 'text-ink-1' : 'text-ink-5'}>{defectForm.assignName || '选择项目成员（可选）'}</span>
              <span className="text-xs text-brand-500">选择</span>
            </button>
            {defectForm.assignTo && (
              <button
                type="button"
                className="text-xs text-ink-4 hover:text-danger"
                onClick={() => setDefectForm((f) => ({ ...f, assignTo: null, assignName: '' }))}
              >
                清除
              </button>
            )}
          </div>
        </Field>
        <Field label="描述" labelWidth={80}>
          <Textarea
            rows={4}
            value={defectForm.description}
            onChange={(e) => setDefectForm((f) => ({ ...f, description: e.target.value }))}
            placeholder="复现步骤、期望结果与实际结果"
          />
        </Field>
        <MemberPickerModal
          open={memberOpen}
          multiple={false}
          title="选择处理人"
          onClose={() => setMemberOpen(false)}
          onConfirm={(list) => {
            const u = list?.[0]
            if (u) setDefectForm((f) => ({ ...f, assignTo: Number.isNaN(Number(u.userId)) ? u.userId : Number(u.userId), assignName: u.name }))
          }}
        />
      </Modal>

      <ConfirmModal
        open={!!leaveTarget}
        onClose={() => setLeaveTarget(null)}
        onConfirm={() => {
          const target = leaveTarget
          setLeaveTarget(null)
          setDirty(false)
          navigate(target)
        }}
        title="离开当前用例"
        content="当前执行结果还没有保存，切换后将丢失未保存的修改。确定继续吗？"
        danger
        confirmText="离开"
      />
    </Page>
  )
}