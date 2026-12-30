import { useEffect, useMemo, useState } from 'react'
import { Button, Checkbox, Modal, Progress, Select, Textarea, toast } from '@/ui'
import { taskAddApi, taskDetailApi, taskEditApi, taskExecutorApi } from '@/api/task'
import { stageListApi } from '@/api/project'
import {
  PRIORITY_OPTIONS,
  TASK_STATUS_OPTIONS,
  WORK_ITEM_TYPE_OPTIONS,
  workItemTypeOf,
} from '@/lib/constants'
import { cn } from '@/lib/cn'
import { fmtDateTime } from '@/lib/format'
import { useAuthStore } from '@/store/auth'
import { WorkItemTypeIcon } from './workItemUi'

const normalizeStages = (raw) => {
  const list = Array.isArray(raw) ? raw : raw?.list || []
  return list.map((s) => ({ ...s, stageId: s.stageId || s.id }))
}

const normalizeExecutors = (raw) => (Array.isArray(raw) ? raw : raw?.list || [])

/** 统一把任务状态与进度收敛到表单字符串态：已完成固定 100，其余 0-99 */
const normalizeFormStatus = (statusValue, processValue) => {
  const rawStatus = Number(statusValue ?? 0)
  const rawProcess = Number(processValue ?? 0)
  if (rawStatus === 2 || rawProcess >= 100) {
    return { status: 2, taskProcess: '100' }
  }
  const safe = Math.max(0, Math.min(99, Number.isFinite(rawProcess) ? rawProcess : 0))
  const normalizedStatus = rawStatus === 3 ? (rawProcess > 0 ? 1 : 0) : rawStatus
  return { status: normalizedStatus, taskProcess: String(Math.trunc(safe)) }
}

const buildFormFromTask = (task, defaults = {}) => {
  const { status, taskProcess } = normalizeFormStatus(task?.status, task?.taskProcess)
  return {
    projectId: task?.projectId || defaults.projectId || '',
    taskName: task?.taskName || '',
    workItemType: task?.workItemType || defaults.workItemType || 'TASK',
    status,
    taskPriority: Number(task?.taskPriority ?? 2),
    userId:
      task?.userId !== null && task?.userId !== undefined
        ? String(task.userId)
        : defaults.userId || '',
    projectStageId: task?.projectStageId || '',
    taskProcess,
    description: task?.description || '',
  }
}

function Field({ label, required, children, hint }) {
  return (
    <div className="min-w-0">
      <div className="mb-1 flex items-center justify-between gap-2">
        <span className="text-xs font-medium text-ink-3">
          {label}
          {required && <span className="ml-0.5 text-danger">*</span>}
        </span>
        {hint && <span className="truncate text-2xs text-ink-4">{hint}</span>}
      </div>
      {children}
    </div>
  )
}

/**
 * 新建 / 编辑工作项弹窗：按 ONES「提需求」卡片组织，
 * 左侧标题与描述，右侧属性区（所属项目、负责人、优先级、状态、所属阶段、进度），
 * 日期只读展示系统自动记录的创建/更新时间，支持继续创建下一个。
 */
export default function WorkItemModal({
  open,
  onClose,
  projectId,
  projects,
  stages,
  executors,
  task,
  defaultType = 'TASK',
  onSaved,
}) {
  const authUser = useAuthStore((s) => s.user)
  const editing = !!task?.taskId
  const hasProjects = Array.isArray(projects) && projects.length > 0
  const allowSwitch = hasProjects
  const [form, setForm] = useState({})
  const [keepCreating, setKeepCreating] = useState(false)
  const [saving, setSaving] = useState(false)
  const [localStages, setLocalStages] = useState([])
  const [localExecutors, setLocalExecutors] = useState([])
  const [detail, setDetail] = useState(null)

  useEffect(() => {
    if (!open) return
    setDetail(null)
    setForm(
      buildFormFromTask(task, {
        projectId: projectId || projects?.[0]?.projectId || '',
        workItemType: defaultType || 'TASK',
        userId: authUser?.userId ? String(authUser.userId) : '',
      })
    )
    setKeepCreating(false)
  }, [open, task, projectId, defaultType, projects, authUser?.userId])

  // 编辑时补拉详情，补齐列表行里没有的阶段、进度和创建/更新时间
  useEffect(() => {
    if (!open || !editing || !task?.taskId) return undefined
    let alive = true
    taskDetailApi(task.taskId)
      .then((d) => {
        if (!alive || !d) return
        setDetail(d)
        setForm((prev) => ({ ...prev, ...buildFormFromTask({ ...task, ...d }) }))
      })
      .catch(() => {
        /* 详情补拉失败时沿用列表行数据 */
      })
    return () => {
      alive = false
    }
  }, [open, editing, task])

  useEffect(() => {
    if (!open || !hasProjects || !form.projectId) return undefined
    let alive = true
    Promise.all([
      stageListApi(form.projectId).catch(() => []),
      taskExecutorApi(form.projectId).catch(() => []),
    ]).then(([st, ex]) => {
      if (!alive) return
      setLocalStages(normalizeStages(st))
      setLocalExecutors(normalizeExecutors(ex))
    })
    return () => {
      alive = false
    }
  }, [open, hasProjects, form.projectId])

  const stageOptions = useMemo(
    () => (hasProjects ? localStages : normalizeStages(stages)).map((s) => ({ label: s.stageName, value: s.stageId })),
    [hasProjects, localStages, stages]
  )
  const executorOptions = useMemo(() => {
    const source = hasProjects ? localExecutors : normalizeExecutors(executors)
    const list = source.map((u) => ({
      label: u.nickName || u.userName || `用户 ${u.userId}`,
      value: String(u.userId),
    }))
    const ensure = (id, label) => {
      if (!id) return
      const value = String(id)
      if (!list.some((o) => o.value === value)) list.unshift({ label, value })
    }
    ensure(authUser?.userId, authUser?.nickName || authUser?.userName || '当前用户')
    ensure(task?.userId, task?.executor || `用户 ${task?.userId ?? ''}`)
    return list
  }, [hasProjects, localExecutors, executors, authUser, task])
  const projectOptions = useMemo(
    () => (projects || []).map((p) => ({ label: p.projectName, value: p.projectId })),
    [projects]
  )

  const patch = (next) => setForm((f) => ({ ...f, ...next }))

  const changeProject = (pid) => {
    setLocalStages([])
    setLocalExecutors([])
    patch({ projectId: pid || '', projectStageId: '', userId: '' })
  }

  const changeStatus = (value) => {
    const status = Number(value)
    const currentProcess = Number(form.taskProcess)
    if (status === 2) {
      patch({ status, taskProcess: '100' })
    } else if (status === 0) {
      patch({ status, taskProcess: '0' })
    } else {
      patch({
        status,
        taskProcess: Number.isFinite(currentProcess) && currentProcess >= 100 ? '99' : form.taskProcess,
      })
    }
  }

  /** 进度输入保留字符串态：允许清空原值重新输入，满 100 自动同步为已完成，低于 100 可从已完成退回 */
  const changeProcess = (rawValue) => {
    const cleaned = String(rawValue ?? '').replace(/[^\d]/g, '').slice(0, 3)
    if (cleaned !== '' && Number(cleaned) > 100) return
    if (cleaned === '') {
      patch({ taskProcess: '' })
      return
    }
    const value = Number(cleaned)
    if (value >= 100) {
      patch({ taskProcess: '100', status: 2 })
      return
    }
    // 已完成状态下改低进度，状态自动回到进行中/未开始，避免进度与状态不一致
    if (Number(form.status) === 2) {
      patch({ taskProcess: cleaned, status: value > 0 ? 1 : 0 })
      return
    }
    if (value > 0 && Number(form.status) === 0) {
      patch({ taskProcess: cleaned, status: 1 })
      return
    }
    patch({ taskProcess: cleaned })
  }

  const resetForNext = () => {
    setForm((f) => ({
      ...f,
      taskName: '',
      description: '',
      taskProcess: '0',
      status: 0,
    }))
  }

  const submit = async () => {
    const title = String(form.taskName || '').trim()
    if (!title) return toast.warning('请输入工作项标题')
    if (!form.projectId) return toast.warning('请选择所属项目')
    if (!form.userId) return toast.warning('请选择负责人')
    const status = Number(form.status)
    const rawProcess = String(form.taskProcess ?? '').trim()
    let taskProcess = 0
    if (status === 2) {
      taskProcess = 100
    } else if (rawProcess !== '') {
      if (!/^\d+$/.test(rawProcess) || Number(rawProcess) > 100) {
        return toast.warning('进度请输入 0-100 的整数')
      }
      taskProcess = Number(rawProcess)
    }
    const effectiveStatus = taskProcess >= 100 ? 2 : status
    const payload = {
      projectId: form.projectId,
      taskName: title,
      workItemType: form.workItemType || 'TASK',
      taskPriority: Number(form.taskPriority ?? 2),
      status: effectiveStatus,
      taskProcess,
      projectStageId: form.projectStageId || stageOptions[0]?.value || undefined,
      userId: Number(form.userId),
      description: String(form.description || '').trim(),
    }
    setSaving(true)
    try {
      if (editing) {
        await taskEditApi({ ...payload, taskId: task.taskId })
        toast.success('工作项已保存')
      } else {
        await taskAddApi(payload)
        toast.success('工作项已创建')
      }
      onSaved?.()
      if (!editing && keepCreating) {
        resetForNext()
      } else {
        onClose?.()
      }
    } catch {
      /* 请求层已提示错误 */
    } finally {
      setSaving(false)
    }
  }

  const typeMeta = workItemTypeOf(form.workItemType)
  const statusValue = Number(form.status)
  const displayProcess = statusValue === 2 ? 100 : Math.max(0, Math.min(100, Number(form.taskProcess) || 0))
  const createdAt = editing ? detail?.createdTime || task?.createdTime : null
  const updatedAt = editing ? detail?.updatedTime || task?.updatedTime : null

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editing ? `编辑${typeMeta.label}` : `新建${typeMeta.label}`}
      subtitle={
        editing
          ? `${task?.identifier || detail?.identifier || ''} · 修改后立即生效`
          : '填写标题与属性，快速创建一个工作项'
      }
      width={920}
      footer={
        <div className="flex w-full items-center justify-between gap-3">
          {!editing ? (
            <Checkbox checked={keepCreating} onChange={setKeepCreating} label="继续创建下一个" />
          ) : (
            <span />
          )}
          <div className="flex items-center gap-2">
            <Button variant="default" onClick={onClose}>
              取消
            </Button>
            <Button variant="primary" loading={saving} onClick={submit}>
              {editing ? '保存' : '创建'}
            </Button>
          </div>
        </div>
      }
    >
      <div className="grid gap-5 pt-3 md:grid-cols-[minmax(0,1fr)_300px]">
        {/* 左侧：工作项类型、标题与描述 */}
        <div className="min-w-0 space-y-4">
          <div>
            <div className="mb-1.5 flex items-center gap-2">
              <span className="text-xs font-medium text-ink-3">
                工作项类型<span className="ml-0.5 text-danger">*</span>
              </span>
              <span className="text-2xs text-ink-4">切换类型会同步更新标题与描述提示</span>
            </div>
            <div className="grid grid-cols-3 gap-2">
              {WORK_ITEM_TYPE_OPTIONS.map((opt) => {
                const active = form.workItemType === opt.value
                return (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => patch({ workItemType: opt.value })}
                    className={cn(
                      'flex h-9 items-center justify-center gap-1.5 rounded-[6px] border text-[13px] font-medium transition-colors',
                      active
                        ? 'border-brand-500 bg-brand-50 text-brand-600'
                        : 'border-line-1 bg-surface-card text-ink-2 hover:border-ink-4 hover:text-ink-1'
                    )}
                  >
                    <WorkItemTypeIcon type={opt.value} size={18} />
                    {opt.label}
                  </button>
                )
              })}
            </div>
          </div>

          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <span className="text-xs font-medium text-ink-3">
                标题<span className="ml-0.5 text-danger">*</span>
              </span>
              <span className="text-2xs tabular-nums text-ink-4">{String(form.taskName || '').length}/120</span>
            </div>
            <input
              value={form.taskName || ''}
              onChange={(e) => patch({ taskName: e.target.value })}
              placeholder={`请输入${typeMeta.label}标题`}
              maxLength={120}
              autoFocus
              className="h-11 w-full rounded-[6px] border border-line-3 bg-surface-card px-3 text-[17px] font-semibold text-ink-0 outline-none transition-[border-color,box-shadow] duration-200 placeholder:font-normal placeholder:text-ink-4 hover:border-ink-4 focus:border-brand-500 focus:shadow-[0_0_0_2px_rgba(0,100,255,0.16)]"
            />
          </div>

          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <span className="text-xs font-medium text-ink-3">描述</span>
              <span className="text-2xs text-ink-4">支持换行，保存后保留排版</span>
            </div>
            <Textarea
              rows={11}
              value={form.description || ''}
              onChange={(e) => patch({ description: e.target.value })}
              placeholder={`补充${typeMeta.label}的背景、验收标准或复现步骤…`}
              className="min-h-[240px] resize-y"
            />
          </div>
        </div>

        {/* 右侧：属性区 */}
        <aside className="min-w-0 self-start rounded-[8px] border border-line-3 bg-[#fafbfd] p-4">
          <div className="mb-3 flex items-center justify-between">
            <span className="text-[13px] font-semibold text-ink-1">属性</span>
            <span className="text-2xs text-ink-4">必填项已标 *</span>
          </div>

          <div className="space-y-3.5">
            {allowSwitch && (
              <Field label="所属项目" required>
                <Select
                  value={form.projectId}
                  onChange={changeProject}
                  options={projectOptions}
                  placeholder="请选择项目"
                  clearable={false}
                  size="sm"
                />
              </Field>
            )}

            <Field label="负责人" required>
              <Select
                value={form.userId}
                onChange={(v) => patch({ userId: v ? String(v) : '' })}
                options={executorOptions}
                placeholder="请选择负责人"
                clearable={false}
                size="sm"
              />
            </Field>

            <div className="grid grid-cols-2 gap-3">
              <Field label="优先级">
                <Select
                  value={form.taskPriority}
                  onChange={(v) => patch({ taskPriority: Number(v ?? 2) })}
                  options={PRIORITY_OPTIONS}
                  clearable={false}
                  size="sm"
                />
              </Field>
              <Field label="状态">
                <Select
                  value={form.status}
                  onChange={changeStatus}
                  options={TASK_STATUS_OPTIONS}
                  clearable={false}
                  size="sm"
                />
              </Field>
            </div>

            <Field label="所属阶段" hint="默认第一个阶段">
              <Select
                value={form.projectStageId}
                onChange={(v) => patch({ projectStageId: v || '' })}
                options={stageOptions}
                placeholder="默认第一个阶段"
                size="sm"
              />
            </Field>

            <Field label="进度">
              <div className="flex items-center gap-2">
                <div className="flex h-8 w-[92px] items-center rounded-[6px] border border-line-1 bg-surface-card px-2 focus-within:border-brand-500 focus-within:shadow-[0_0_0_2px_rgba(0,100,255,0.16)]">
                  <input
                    type="text"
                    inputMode="numeric"
                    maxLength={3}
                    value={form.taskProcess ?? ''}
                    onChange={(e) => changeProcess(e.target.value)}
                    placeholder="0"
                    aria-label="进度"
                    className="min-w-0 flex-1 bg-transparent text-right text-sm tabular-nums text-ink-1 outline-none placeholder:text-ink-4"
                  />
                  <span className="ml-1 text-xs text-ink-3">%</span>
                </div>
                <Progress value={displayProcess} size="sm" className="flex-1" />
              </div>
              <p className="mt-1.5 text-2xs leading-4 text-ink-4">
                可输入 0-100，输入 100 自动标记为已完成，改低会自动退回进行中
              </p>
            </Field>
          </div>

          <div className="mt-4 space-y-1.5 border-t border-line-3 pt-3 text-2xs text-ink-4">
            <div className="flex items-center justify-between gap-2">
              <span>创建时间</span>
              <span className="tabular-nums text-ink-3">
                {editing ? fmtDateTime(createdAt) : '保存后自动记录'}
              </span>
            </div>
            <div className="flex items-center justify-between gap-2">
              <span>更新时间</span>
              <span className="tabular-nums text-ink-3">
                {editing ? fmtDateTime(updatedAt) : '保存后自动记录'}
              </span>
            </div>
          </div>
        </aside>
      </div>
    </Modal>
  )
}