import { useEffect, useState } from 'react'
import { Archive, ArchiveRestore, Trash2 } from 'lucide-react'
import { Button, Drawer, Field, Input, Select, Textarea, toast } from '@/ui'
import { projectEditApi } from '@/api/project'
import { RUN_STAGE_EDIT_OPTIONS } from '@/lib/constants'
import { toDateTime } from '@/lib/format'
import { useDeptOptions } from '@/lib/useDeptOptions'

const toDateInput = (v) => (v ? String(v).slice(0, 10) : '')

const EMPTY = {
  projectName: '',
  leaderName: '',
  collegeId: null,
  closeBeginTime: '',
  closeEndTime: '',
  runStage: 1,
  description: '',
}

/**
 * 项目设置抽屉（项目列表与项目详情共用）：仅支持编辑已有项目的基础信息与执行阶段。
 * 新建项目统一走申报审批（/apply?new=1&type=PROJECT_APPLY），审批通过后自动立项。
 */
export default function ProjectFormDrawer({
  open,
  onClose,
  project = null,
  depts: deptsProp,
  onSaved,
  onArchive,
  onDelete,
}) {
  const isEdit = !!project?.projectId
  const autoDepts = useDeptOptions(project?.collegeId ? [project] : [])
  const depts = deptsProp || autoDepts
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    if (isEdit) {
      setForm({
        projectName: project.projectName || '',
        leaderName: project.leaderName || project.nickName || '',
        collegeId: project.collegeId ? Number(project.collegeId) : null,
        collegeName: project.collegeName || '',
        closeBeginTime: toDateInput(project.closeBeginTime),
        closeEndTime: toDateInput(project.closeEndTime),
        // 历史值 2（中期已通过）对外就是“进行中”，编辑时归一到 1
        runStage: Number(project.runStage) === 3 ? 3 : Number(project.runStage) === 9 ? 9 : 1,
        description: project.description || '',
      })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, isEdit, project?.projectId])

  const patch = (p) => setForm((f) => ({ ...f, ...p }))

  const submit = async () => {
    if (!isEdit) return
    const name = form.projectName.trim()
    if (!name) return toast.warning('请输入项目名称')
    if (form.closeBeginTime && form.closeEndTime && form.closeBeginTime > form.closeEndTime) {
      return toast.warning('开始日期不能晚于结束日期')
    }
    const dept = depts.find((d) => String(d.value) === String(form.collegeId))
    const common = {
      projectName: name,
      leaderName: form.leaderName.trim(),
      collegeId: dept ? Number(dept.value) : form.collegeId || undefined,
      collegeName: dept?.label || form.collegeName || '',
      closeBeginTime: toDateTime(form.closeBeginTime) || null,
      closeEndTime: toDateTime(form.closeEndTime) || null,
      description: form.description.trim(),
    }
    if (form.collegeName && !dept) common.collegeName = form.collegeName
    setSaving(true)
    try {
      await projectEditApi({
        projectId: project.projectId,
        ...common,
        runStage: Number(form.runStage),
      })
      toast.success('项目设置已保存')
      onSaved?.()
      onClose?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  return (
    <Drawer
      open={open}
      onClose={onClose}
      width={560}
      title="项目设置"
      subtitle={project ? `${project.projectCode || project.prefix || ''} · 仅基础信息与执行阶段可编辑` : ''}
      footer={
        <>
          {isEdit && onArchive && (
            <Button
              variant="default"
              icon={Number(project?.status) === 2 ? ArchiveRestore : Archive}
              onClick={() => onArchive?.(project)}
              className="mr-auto"
            >
              {Number(project?.status) === 2 ? '取消归档' : '归档'}
            </Button>
          )}
          {isEdit && onDelete && (
            <Button
              variant="ghost"
              icon={Trash2}
              className="mr-auto text-danger hover:bg-danger-bg hover:text-danger-fg"
              onClick={() => onDelete?.(project)}
            >
              删除
            </Button>
          )}
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button variant="primary" loading={saving} onClick={submit}>
            保存
          </Button>
        </>
      }
    >
      <div className="space-y-1">
        <Field label="项目名称" required>
          <Input
            value={form.projectName}
            maxLength={60}
            onChange={(e) => patch({ projectName: e.target.value })}
            placeholder="例如：2026 年智能问答平台升级项目"
          />
        </Field>
        <div className="grid grid-cols-2 gap-x-4">
          <Field label="执行阶段" labelWidth={72}>
            <Select
              value={form.runStage}
              onChange={(v) => patch({ runStage: Number(v ?? 1) })}
              options={RUN_STAGE_EDIT_OPTIONS}
              clearable={false}
            />
          </Field>
          <Field label="负责人" labelWidth={72}>
            <Input
              value={form.leaderName}
              maxLength={30}
              onChange={(e) => patch({ leaderName: e.target.value })}
              placeholder="负责人姓名"
            />
          </Field>
          <Field label="所属部门" labelWidth={72}>
            <Select
              value={form.collegeId}
              onChange={(v) => patch({ collegeId: v ? Number(v) : null })}
              options={depts}
              placeholder="选择部门"
            />
          </Field>
          <Field label="开始日期" labelWidth={72}>
            <Input
              type="date"
              value={form.closeBeginTime}
              onChange={(e) => patch({ closeBeginTime: e.target.value })}
            />
          </Field>
          <Field label="结束日期" labelWidth={72}>
            <Input
              type="date"
              value={form.closeEndTime}
              onChange={(e) => patch({ closeEndTime: e.target.value })}
            />
          </Field>
        </div>
        <Field label="项目简介">
          <Textarea
            rows={4}
            value={form.description}
            onChange={(e) => patch({ description: e.target.value })}
            placeholder="一句话说明项目目标与范围"
          />
        </Field>
      </div>
    </Drawer>
  )
}