import { useEffect, useState } from 'react'
import { UserPlus, Trash2 } from 'lucide-react'
import {
  Avatar,
  Button,
  ConfirmModal,
  Empty,
  Modal,
  Select,
  Tag,
  toast,
} from '@/ui'
import { memberInviteApi, memberRemoveApi } from '@/api/project'
import { userListApi } from '@/api/system'
import { fmtDate } from '@/lib/format'
import { cn } from '@/lib/cn'

/**
 * 项目详情 →「成员」：ONES 风格成员表，支持添加 / 移除成员，
 * 并展示每位成员当前负责的工作项数量。
 */
export default function ProjectMembers({ projectId, project, members = [], tasks = [], reloadMembers }) {
  const [addOpen, setAddOpen] = useState(false)
  const [userOptions, setUserOptions] = useState([])
  const [pickUser, setPickUser] = useState(null)
  const [saving, setSaving] = useState(false)
  const [removeTarget, setRemoveTarget] = useState(null)

  useEffect(() => {
    if (!addOpen) return
    setPickUser(null)
    userListApi({ pageNum: 1, pageSize: 200 })
      .then((r) => setUserOptions(r?.list || []))
      .catch(() => setUserOptions([]))
  }, [addOpen])

  const memberIds = new Set(members.map((m) => String(m.userId)))
  const candidates = userOptions
    .filter((u) => !memberIds.has(String(u.userId)))
    .map((u) => ({
      label: `${u.nickName || u.userName}${u.dept?.deptName || u.deptName ? ` · ${u.dept?.deptName || u.deptName}` : ''}`,
      value: String(u.userId),
    }))

  const taskCountOf = (m) =>
    tasks.filter((t) => String(t.userId) === String(m.userId) || (t.executor && t.executor === m.nickName)).length

  const isProjectOwner = (m) =>
    (project?.userId && String(project.userId) === String(m.userId)) ||
    (project?.leaderName && project.leaderName === (m.nickName || m.userName))

  const orderedMembers = [...members].sort(
    (a, b) => Number(isProjectOwner(b)) - Number(isProjectOwner(a))
  )

  const addMember = async () => {
    if (!pickUser) return toast.warning('请选择要添加的成员')
    const found = userOptions.find((u) => String(u.userId) === String(pickUser))
    setSaving(true)
    try {
      await memberInviteApi({ projectId, userIdList: [Number(pickUser)] })
      await reloadMembers?.()
      toast.success(`已添加 ${found?.nickName || '成员'}`)
      setAddOpen(false)
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  const removeMember = async () => {
    const target = removeTarget
    if (!target) return
    try {
      await memberRemoveApi({ projectId, userIdList: [Number(target.userId)] })
      await reloadMembers?.()
      toast.success(`已移除 ${target.nickName}`)
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line-3 px-1 pb-3">
        <div className="flex items-center gap-2 text-[13px] text-ink-3">
          共 <b className="font-medium text-ink-1">{members.length}</b> 名成员
          <span className="text-ink-4">· 项目负责人：{project?.leaderName || project?.nickName || '—'}</span>
        </div>
        <Button variant="primary" size="sm" icon={UserPlus} onClick={() => setAddOpen(true)}>
          添加成员
        </Button>
      </div>

      {members.length === 0 ? (
        <Empty text="还没有项目成员" action={<Button size="sm" icon={UserPlus} onClick={() => setAddOpen(true)}>添加成员</Button>} />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[760px] table-fixed border-collapse text-left">
            <thead>
              <tr className="h-9 border-b border-line-3 bg-surface-subtle text-xs text-ink-3">
                <th className="w-[260px] px-4 font-medium">成员</th>
                <th className="w-[140px] px-4 font-medium">角色</th>
                <th className="w-[160px] px-4 font-medium">部门</th>
                <th className="w-[140px] px-4 font-medium">加入时间</th>
                <th className="w-[120px] px-4 font-medium">负责工作项</th>
                <th className="w-[90px] px-4 text-right font-medium">操作</th>
              </tr>
            </thead>
            <tbody>
              {orderedMembers.map((m) => {
                const isOwner = isProjectOwner(m)
                return (
                  <tr key={m.userId} className="group h-12 border-b border-line-3/80 text-[13px] transition-colors hover:bg-surface-hover">
                    <td className="px-4">
                      <span className="flex min-w-0 items-center gap-2.5">
                        <Avatar name={m.nickName || m.userName} size={28} />
                        <span className="min-w-0">
                          <span className="block truncate font-medium text-ink-1">{m.nickName || m.userName}</span>
                          {m.userName && <span className="block truncate text-2xs text-ink-4">{m.userName}</span>}
                        </span>
                      </span>
                    </td>
                    <td className="px-4">
                      <Tag tone={isOwner ? 'primary' : 'default'}>{isOwner ? '项目负责人' : '项目成员'}</Tag>
                    </td>
                    <td className="px-4">
                      <span className="block truncate text-xs text-ink-2">{m.deptName || '—'}</span>
                    </td>
                    <td className="px-4 text-xs tabular-nums text-ink-3">{fmtDate(m.joinedTime)}</td>
                    <td className="px-4 text-xs tabular-nums text-ink-2">{taskCountOf(m)} 项</td>
                    <td className="px-4 text-right">
                      <button
                        type="button"
                        disabled={isOwner}
                        onClick={() => setRemoveTarget(m)}
                        className={cn(
                          'inline-flex h-7 items-center gap-1 rounded-[4px] px-2 text-xs transition-colors',
                          isOwner
                            ? 'cursor-not-allowed text-ink-5'
                            : 'text-ink-3 opacity-0 group-hover:opacity-100 hover:bg-danger-bg hover:text-danger-fg'
                        )}
                        title={isOwner ? '项目负责人不能被移除' : '移除成员'}
                      >
                        <Trash2 size={13} />
                        移除
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}

      <Modal
        open={addOpen}
        onClose={() => setAddOpen(false)}
        title="添加项目成员"
        subtitle="选择一位成员加入本项目，加入后可参与工作项协作。"
        width={480}
        footer={
          <>
            <Button variant="default" onClick={() => setAddOpen(false)}>
              取消
            </Button>
            <Button variant="primary" loading={saving} onClick={addMember}>
              添加
            </Button>
          </>
        }
      >
        <div className="pt-2">
          <Select
            value={pickUser}
            onChange={setPickUser}
            options={candidates}
            placeholder={candidates.length ? '请选择成员' : '没有可添加的用户'}
            disabled={!candidates.length}
          />
        </div>
      </Modal>

      <ConfirmModal
        open={!!removeTarget}
        onClose={() => setRemoveTarget(null)}
        title="移除成员"
        content={`确定将「${removeTarget?.nickName || ''}」移出本项目吗？`}
        danger
        confirmText="移除"
        onConfirm={removeMember}
      />
    </div>
  )
}