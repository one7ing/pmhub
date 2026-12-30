import { useCallback, useEffect, useState } from 'react'
import { Copy, CornerDownRight, Plus, Pencil, Send, Trash2 } from 'lucide-react'
import {
  Avatar,
  Button,
  ConfirmModal,
  Drawer,
  Empty,
  Loading,
  Progress,
  Textarea,
  toast,
} from '@/ui'
import {
  taskChildAddApi,
  taskChildApi,
  taskCommentApi,
  taskDeleteApi,
  taskDetailApi,
  taskLogApi,
} from '@/api/task'
import { fmtDateTime } from '@/lib/format'
import { StatusBadge, UserCell, WorkItemTypeBadge, PriorityBadge } from './workItemUi'

function MetaRow({ label, children }) {
  return (
    <div className="grid grid-cols-[84px_minmax(0,1fr)] items-center gap-3 py-1.5">
      <span className="text-xs text-ink-3">{label}</span>
      <div className="min-w-0 text-[13px] text-ink-1">{children}</div>
    </div>
  )
}

/**
 * 工作项详情抽屉：属性、描述、子工作项、评论与动态，
 * 支持直接新增子工作项、发表评论、进入编辑或删除。
 */
export default function WorkItemDrawer({ open, taskId, onClose, onEdit, onDeleted, onChanged }) {
  const [task, setTask] = useState(null)
  const [children, setChildren] = useState([])
  const [logs, setLogs] = useState([])
  const [loading, setLoading] = useState(false)
  const [comment, setComment] = useState('')
  const [posting, setPosting] = useState(false)
  const [childName, setChildName] = useState('')
  const [addingChild, setAddingChild] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)

  const load = useCallback(async () => {
    if (!taskId) return
    setLoading(true)
    try {
      const [detail, childRes, logRes] = await Promise.all([
        taskDetailApi(taskId),
        taskChildApi(taskId).catch(() => []),
        taskLogApi({ taskId, logType: -1, pageNum: 1, pageSize: 30 }).catch(() => ({ list: [] })),
      ])
      setTask(detail || null)
      setChildren(Array.isArray(childRes) ? childRes : childRes?.list || [])
      setLogs(logRes?.list || [])
    } catch {
      setTask(null)
    } finally {
      setLoading(false)
    }
  }, [taskId])

  useEffect(() => {
    if (!open) return
    setComment('')
    setChildName('')
    load()
  }, [open, taskId, load])

  const copyIdentifier = async () => {
    if (!task?.identifier) return
    try {
      await navigator.clipboard.writeText(task.identifier)
      toast.success(`已复制编号 ${task.identifier}`)
    } catch {
      toast.warning('浏览器不支持一键复制，请手动选择编号')
    }
  }

  const postComment = async () => {
    const content = comment.trim()
    if (!content) return toast.warning('请输入评论内容')
    setPosting(true)
    try {
      await taskCommentApi({ taskId, projectId: task?.projectId, comment: content })
      setComment('')
      toast.success('评论已发表')
      await load()
      onChanged?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setPosting(false)
    }
  }

  const addChild = async () => {
    const name = childName.trim()
    if (!name) return toast.warning('请输入子工作项标题')
    setAddingChild(true)
    try {
      await taskChildAddApi({
        taskId,
        projectId: task?.projectId,
        taskName: name,
        workItemType: 'TASK',
      })
      setChildName('')
      toast.success('子工作项已创建')
      await load()
      onChanged?.()
    } catch {
      /* 请求层已提示 */
    } finally {
      setAddingChild(false)
    }
  }

  const removeTask = async () => {
    try {
      await taskDeleteApi({ taskIdList: [taskId] })
      toast.success('工作项已删除')
      onDeleted?.()
      onClose?.()
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <>
      <Drawer
        open={open}
        onClose={onClose}
        width={680}
        title={task?.taskName || '工作项详情'}
        subtitle={
          task
            ? `${task.identifier || '未编号'} · ${task.workItemTypeName || '工作项'} · ${task.projectName || ''}`
            : ''
        }
        footer={
          task ? (
            <>
              <Button
                variant="default"
                icon={Trash2}
                className="text-danger hover:border-danger-border hover:bg-danger-bg hover:text-danger-fg"
                onClick={() => setConfirmDelete(true)}
              >
                删除
              </Button>
              <span className="flex-1" />
              <Button variant="default" onClick={onClose}>
                关闭
              </Button>
              <Button
                variant="primary"
                icon={Pencil}
                disabled={task.canEdit === false}
                title={task.canEdit === false ? '当前账号没有编辑权限' : undefined}
                onClick={() => onEdit?.(task)}
              >
                编辑
              </Button>
            </>
          ) : undefined
        }
      >
        {loading && !task ? (
          <div className="py-16">
            <Loading />
          </div>
        ) : !task ? (
          <Empty text="没有找到该工作项，可能已被删除" />
        ) : (
          <div className="space-y-5">
            <div className="flex flex-wrap items-center gap-2">
              <WorkItemTypeBadge type={task.workItemType} />
              <StatusBadge status={task.status} />
              <PriorityBadge value={task.taskPriority} />
              {task.identifier && (
                <button
                  type="button"
                  onClick={copyIdentifier}
                  className="inline-flex items-center gap-1 rounded-[4px] bg-surface-subtle px-1.5 py-0.5 font-mono text-2xs text-ink-3 transition-colors hover:text-brand-600"
                  title="复制编号"
                >
                  {task.identifier}
                  <Copy size={11} />
                </button>
              )}
            </div>

            <div className="rounded-[8px] border border-line-3 px-4 py-1">
              <div className="grid grid-cols-2 gap-x-8">
                <MetaRow label="负责人">
                  <UserCell name={task.executor} />
                </MetaRow>
                <MetaRow label="所属阶段">{task.stageName || '—'}</MetaRow>
                <MetaRow label="进度">
                  <Progress value={task.status === 2 ? 100 : task.taskProcess} size="sm" showLabel />
                </MetaRow>
                <MetaRow label="创建人">{task.createdByName || task.createdBy || '—'}</MetaRow>
                <MetaRow label="创建时间">
                  <span className="tabular-nums">{fmtDateTime(task.createdTime)}</span>
                </MetaRow>
                <MetaRow label="更新时间">
                  <span className="tabular-nums">{fmtDateTime(task.updatedTime)}</span>
                </MetaRow>
              </div>
            </div>

            <section>
              <h3 className="mb-2 text-[13px] font-semibold text-ink-1">描述</h3>
              {task.description ? (
                <p className="whitespace-pre-wrap rounded-[6px] bg-surface-subtle px-3 py-2.5 text-[13px] leading-6 text-ink-2">
                  {task.description}
                </p>
              ) : (
                <p className="text-xs text-ink-4">暂无描述</p>
              )}
            </section>

            <section>
              <div className="mb-2 flex items-center justify-between">
                <h3 className="text-[13px] font-semibold text-ink-1">
                  子工作项 <span className="ml-1 font-normal text-ink-4">{children.length}</span>
                </h3>
              </div>
              <div className="divide-y divide-line-3 rounded-[6px] border border-line-3">
                {children.length === 0 ? (
                  <div className="px-3 py-3 text-xs text-ink-4">还没有子工作项</div>
                ) : (
                  children.map((c) => (
                    <div key={c.taskId} className="flex items-center gap-2 px-3 py-2">
                      <CornerDownRight size={13} className="shrink-0 text-ink-4" />
                      <span className="min-w-0 flex-1 truncate text-[13px] text-ink-1">{c.taskName}</span>
                      <StatusBadge status={c.status} />
                      <UserCell name={c.executor} size={18} className="w-[76px]" emptyText="—" />
                    </div>
                  ))
                )}
                <div className="flex items-center gap-2 bg-surface-subtle/60 px-3 py-2">
                  <Plus size={14} className="text-ink-4" />
                  <input
                    value={childName}
                    onChange={(e) => setChildName(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') addChild()
                    }}
                    placeholder="添加子工作项，回车确认"
                    className="h-7 min-w-0 flex-1 bg-transparent text-xs text-ink-1 outline-none placeholder:text-ink-4"
                  />
                  <Button size="xs" variant="default" loading={addingChild} disabled={!childName.trim()} onClick={addChild}>
                    添加
                  </Button>
                </div>
              </div>
            </section>

            <section>
              <h3 className="mb-2 text-[13px] font-semibold text-ink-1">评论与动态</h3>
              <div className="mb-3 flex items-start gap-2">
                <Textarea
                  rows={2}
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  placeholder="添加评论，支持回车换行，点击右侧按钮发表"
                  className="min-h-[60px] flex-1"
                />
                <Button variant="primary" size="sm" icon={Send} loading={posting} onClick={postComment}>
                  发表
                </Button>
              </div>
              {logs.length === 0 ? (
                <p className="text-xs text-ink-4">暂无动态</p>
              ) : (
                <ul className="space-y-3">
                  {logs.map((log, idx) => (
                    <li key={log.id || idx} className="flex items-start gap-2.5">
                      <Avatar name={log.operator || '系统'} size={24} />
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-baseline gap-x-2">
                          <span className="text-xs font-medium text-ink-1">{log.operator || '系统'}</span>
                          <span className="text-2xs text-ink-4">{fmtDateTime(log.createdAt)}</span>
                        </div>
                        <p className="mt-0.5 whitespace-pre-wrap break-words text-[13px] leading-5 text-ink-2">
                          {log.action || '更新了工作项'}
                        </p>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          </div>
        )}
      </Drawer>

      <ConfirmModal
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        title="删除工作项"
        content={`确定删除「${task?.taskName || ''}」吗？删除后不可在工作项列表中查看。`}
        danger
        confirmText="确认删除"
        onConfirm={removeTask}
      />
    </>
  )
}