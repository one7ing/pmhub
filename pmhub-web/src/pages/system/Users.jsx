import { useEffect, useRef, useState } from 'react'
import { Plus, MoreHorizontal, Search, Trash2, Pencil, KeyRound, Upload, Download, FileDown, ShieldCheck } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  DataTable,
  Tag,
  Avatar,
  Pagination,
  SearchInput,
  Select,
  Modal,
  ConfirmModal,
  Field,
  Input,
  Dropdown,
  Checkbox,
  ColumnSettingsButton,
  toast,
  Empty,
} from '@/ui'
import { userListApi, userAddApi, userEditApi, userDeleteApi, userDetailApi, userChangeStatusApi, userResetPwdApi, userAuthRoleGetApi, userAuthRoleApi, userImportDataApi, userImportTemplateApi, userExportApi, userDeptTreeApi, roleListApi } from '@/api/system'
import { downloadFromApi } from '@/lib/download'
import ExportButton from '@/components/file/ExportButton'
import { getRoleTone } from '@/lib/roleAppearance'
import { fmtDate } from '@/lib/format'
import { useSessionState } from '@/lib/useSessionState'
import { useColumnPreferences } from '@/lib/useColumnPreferences'

const flattenDept = (nodes = [], out = []) => {
  nodes.forEach((n) => {
    out.push({ deptId: n.id, deptName: n.label })
    if (n.children?.length) flattenDept(n.children, out)
  })
  return out
}

/**
 * 角色名缓存：/system/user/list 后端只返回 roles: []（不联表），
 * 因此对当前页每个用户补查一次 /system/user/authRole/{userId}，
 * 结果按 userId 缓存，翻页/重进页面不再重复请求；修改角色后删除对应缓存。
 */
const roleNameCache = new Map()

export default function Users() {
  const [kw, setKw] = useSessionState('pmhub:users:kw', '')
  const [status, setStatus] = useSessionState('pmhub:users:status', null)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useSessionState('pmhub:users:pageSize', 10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [editing, setEditing] = useState(null)
  const [open, setOpen] = useState(false)
  const [resetUser, setResetUser] = useState(null)
  const [roleUser, setRoleUser] = useState(null)
  const [deleteUser, setDeleteUser] = useState(null)
  const [roles, setRoles] = useState([])
  const [depts, setDepts] = useState([])
  // userId → 角色名（列表接口不返回角色，按页补查后缓存）
  const [roleMap, setRoleMap] = useState({})
  const fileRef = useRef(null)

  useEffect(() => {
    roleListApi({ pageNum: 1, pageSize: 100 }).then((r) => setRoles(r?.list || r?.rows || [])).catch(() => {})
    userDeptTreeApi().then((r) => setDepts(flattenDept(r?.data || r || []))).catch(() => {})
  }, [])

  const load = (override = {}) => {
    setLoading(true)
    userListApi({
      pageNum: override.pageNum ?? page,
      pageSize: override.pageSize ?? pageSize,
      keyword: override.keyword ?? kw,
      status: override.status ?? status ?? undefined,
    })
      .then((r) => {
        const list = r?.rows || r?.list || []
        setRows(list)
        setTotal(r?.total || 0)
        ensureRoleNames(list)
      })
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }

  // 补齐当前页用户的角色名：已缓存的直接用，未缓存的并发补查一次
  const ensureRoleNames = (list) => {
    const pending = list.map((u) => String(u.userId)).filter((id) => !roleNameCache.has(id))
    if (!pending.length) {
      setRoleMap(Object.fromEntries(roleNameCache))
      return
    }
    Promise.all(
      pending.map((id) =>
        userAuthRoleGetApi(id)
          .then((res) => {
            const all = res?.roles || res?.data?.roles || []
            roleNameCache.set(id, all.filter((x) => x.flag).map((x) => x.roleName).join('、'))
          })
          .catch(() => roleNameCache.set(id, ''))
      )
    ).then(() => setRoleMap(Object.fromEntries(roleNameCache)))
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pageSize, status])

  const columns = [
    {
      key: 'nickName', title: '用户',
      render: (u) => (
        <div className="flex items-center gap-3">
          <Avatar name={u.nickName} size={34} />
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-ink-1">{u.nickName}</p>
            <p className="truncate font-mono text-xs leading-5 text-ink-4">{u.userName}</p>
          </div>
        </div>
      ),
    },
    { key: 'deptName', title: '所属部门', width: 220, render: (u) => <span className="block truncate text-[13px] text-ink-3">{u.deptName || '—'}</span> },
    { key: 'phonenumber', title: '手机号', width: 140, render: (u) => <span className="tnum font-mono text-[13px] text-ink-3">{u.phonenumber || '—'}</span> },
    {
      key: 'roleNames', title: '角色', width: 190,
      render: (u) => {
        const name = u.roleNames || roleMap[String(u.userId)] || ''
        if (!name) return <span className="text-ink-5">—</span>
        return (
          <div className="flex flex-wrap gap-1">
            {name.split('、').filter(Boolean).map((roleName) => (
              <Tag key={roleName} tone={getRoleTone({ roleName })}>{roleName}</Tag>
            ))}
          </div>
        )
      },
    },
    {
      key: 'status', title: '状态', width: 90,
      render: (u) => <Tag tone={u.status === '0' ? 'success' : 'default'} dot>{u.status === '0' ? '正常' : '停用'}</Tag>,
    },
    { key: 'createdAt', title: '创建时间', width: 160, render: (u) => <span className="tnum text-[13px] text-ink-4">{fmtDate(u.createdAt, 'YYYY-MM-DD HH:mm')}</span> },
    {
      key: 'op', title: '操作', width: 140, align: 'right',
      render: (u) => (
        <div className="flex items-center justify-end gap-0.5" onClick={(e) => e.stopPropagation()}>
          <Button variant="text" size="sm" iconName="Edit" onClick={async () => {
            const detail = await userDetailApi(u.userId).catch(() => null)
            setEditing(detail?.data || detail || u)
            setOpen(true)
          }}>编辑</Button>
          <Dropdown
            align="right"
            button={<Button variant="text" size="sm">更多</Button>}
            items={[
              {
                key: 'status',
                label: u.status === '0' ? '停用账号' : '启用账号',
                onClick: async () => {
                  await userChangeStatusApi({ userId: u.userId, status: u.status === '0' ? '1' : '0' })
                  toast.success('状态已更新')
                  load()
                },
              },
              { key: 'pwd', label: '重置密码', icon: KeyRound, onClick: () => setResetUser(u) },
              { key: 'role', label: '分配角色', icon: ShieldCheck, onClick: () => setRoleUser(u) },
              {
                key: 'del', label: '删除用户', icon: Trash2, danger: true,
                onClick: () => setDeleteUser(u),
              },
            ]}
          />
        </div>
      ),
    },
  ]

  const columnPrefs = useColumnPreferences('system-users', columns)

  return (
    <Page>
      <PageHeader
        title="用户管理"
        extra={(
          <>
            <input ref={fileRef} type="file" accept=".xls,.xlsx" className="hidden" onChange={async (e) => {
              const f = e.target.files?.[0]
              e.target.value = ''
              if (!f) return
              try { await userImportDataApi(f); toast.success('导入完成'); load() } catch { /* 请求层已提示 */ }
            }} />
            <Button icon={Upload} onClick={() => fileRef.current?.click()}>导入</Button>
            <ExportButton icon={Download} action={() => userExportApi({})} successText="导出任务已创建，可在任务中心查看/下载">导出</ExportButton>
            <Button icon={FileDown} onClick={() => downloadFromApi(() => userImportTemplateApi(), '用户导入模板.xlsx')}>模板</Button>
            <Button variant="primary" icon={Plus} onClick={() => { setEditing(null); setOpen(true) }}>新增用户</Button>
          </>
        )}
      />

      <Toolbar>
        <SearchInput
          value={kw}
          onChange={setKw}
          onClear={() => load({ keyword: '', pageNum: 1 })}
          onKeyDown={(e) => e.key === 'Enter' && load({ pageNum: 1 })}
          placeholder="搜索昵称 / 账号 / 手机号"
          className="w-[260px]"
        />
        <Select
          value={status}
          onChange={setStatus}
          options={[{ label: '正常', value: '0' }, { label: '停用', value: '1' }]}
          placeholder="全部状态"
          className="w-[140px]"
        />
        <div className="ml-auto">
          <ColumnSettingsButton
            columns={columns}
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
          rowKey="userId"
          columns={columnPrefs.visibleColumns}
          minWidth={1000}
          emptyText="没有匹配的用户"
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

      <UserModal
        open={open}
        user={editing}
        depts={depts}
        roles={roles}
        onClose={() => setOpen(false)}
        onDone={() => { setOpen(false); load() }}
      />
      <ResetPwdModal user={resetUser} onClose={() => setResetUser(null)} />
      <AssignRoleModal
        user={roleUser}
        roles={roles}
        onClose={() => setRoleUser(null)}
        onDone={() => {
          // 角色变更后清掉缓存，重新补查一次
          if (roleUser?.userId) roleNameCache.delete(String(roleUser.userId))
          setRoleUser(null)
          load()
        }}
      />
      <ConfirmModal
        open={!!deleteUser}
        title="删除用户"
        danger
        confirmText="确认删除"
        content={`确定删除用户「${deleteUser?.nickName || ''}」吗？删除后该账号将无法登录，操作不可恢复。`}
        onClose={() => setDeleteUser(null)}
        onConfirm={async () => {
          if (!deleteUser) return
          await userDeleteApi(deleteUser.userId)
          toast.success('已删除')
          setDeleteUser(null)
          load()
        }}
      />
    </Page>
  )
}

function ResetPwdModal({ user, onClose }) {
  const [password, setPassword] = useState('')
  useEffect(() => { setPassword('') }, [user])
  return (
    <Modal open={!!user} onClose={onClose} title={`重置密码 · ${user?.nickName || ''}`} width={420}
      footer={<><Button onClick={onClose}>取消</Button><Button variant="primary" onClick={async () => {
        if (!password || password.length < 6) return toast.warning('密码至少 6 位')
        await userResetPwdApi({ userId: user.userId, password })
        toast.success('密码已重置')
        onClose()
      }}>保存</Button></>}>
      <Field label="新密码" required><Input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="至少 6 位" /></Field>
    </Modal>
  )
}

function AssignRoleModal({ user, roles, onClose, onDone }) {
  const [checked, setChecked] = useState([])
  const [saving, setSaving] = useState(false)
  useEffect(() => {
    if (!user) return
    userAuthRoleGetApi(user.userId).then((r) => {
      const list = r?.roles || []
      setChecked(list.filter((x) => x.flag).map((x) => Number(x.roleId)))
    }).catch(() => setChecked([]))
  }, [user])
  return (
    <Modal open={!!user} onClose={onClose} title={`分配角色 · ${user?.nickName || ''}`} width={560}
      footer={<><Button onClick={onClose}>取消</Button><Button variant="primary" loading={saving} onClick={async () => {
        setSaving(true)
        try { await userAuthRoleApi(user.userId, checked); toast.success('角色已保存'); onDone() } finally { setSaving(false) }
      }}>保存</Button></>}>
      <div className="max-h-[360px] space-y-2 overflow-auto">
        {roles.map((r) => (
          <label key={r.roleId} className="flex cursor-pointer items-center gap-3 rounded-md border border-line-2 px-3 py-2.5 transition-colors hover:border-brand-300 hover:bg-surface-hover">
            <Checkbox checked={checked.includes(Number(r.roleId))} onChange={() => setChecked((v) => v.includes(Number(r.roleId)) ? v.filter((x) => x !== Number(r.roleId)) : [...v, Number(r.roleId)])} />
            <div><p className="text-sm text-ink-1">{r.roleName}</p><p className="font-mono text-2xs text-ink-4">{r.roleKey}</p></div>
          </label>
        ))}
      </div>
    </Modal>
  )
}

function UserModal({ open, user, depts = [], roles = [], onClose, onDone }) {
  const [form, setForm] = useState({ nickName: '', userName: '', phonenumber: '', email: '', status: '0', deptId: '' })
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm(
      user
        ? { ...user }
        : { nickName: '', userName: '', phonenumber: '', email: '', status: '0', deptId: '' }
    )
  }, [open, user])

  const submit = async () => {
    if (!form.nickName || !form.userName) return toast.warning('昵称和账号为必填项')
    setSaving(true)
    try {
      if (user) await userEditApi(form)
      else await userAddApi(form)
      toast.success(user ? '已保存' : '已创建')
      onDone?.()
    } catch {
      /* 已提示 */
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={user ? '编辑用户' : '新增用户'}
      width={640}
      footer={
        <>
          <Button onClick={onClose}>取消</Button>
          <Button variant="primary" loading={saving} onClick={submit}>保存</Button>
        </>
      }
    >
      <div className="grid grid-cols-2 gap-x-6">
        <Field label="昵称" required labelWidth={72}>
          <Input value={form.nickName} onChange={(e) => setForm((f) => ({ ...f, nickName: e.target.value }))} placeholder="显示名" />
        </Field>
        <Field label="账号" required labelWidth={72}>
          <Input value={form.userName} onChange={(e) => setForm((f) => ({ ...f, userName: e.target.value }))} placeholder="登录账号" />
        </Field>
        <Field label="手机号" labelWidth={72}>
          <Input value={form.phonenumber} onChange={(e) => setForm((f) => ({ ...f, phonenumber: e.target.value }))} placeholder="11 位手机号" />
        </Field>
        <Field label="邮箱" labelWidth={72}>
          <Input value={form.email} onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))} placeholder="选填" />
        </Field>
      </div>
      <Field label="部门" labelWidth={72}>
        <Select
          value={form.deptId}
          onChange={(v) => setForm((f) => ({ ...f, deptId: v }))}
          options={depts.map((d) => ({ label: d.deptName, value: d.deptId }))}
          placeholder="选择所属部门"
          searchable
        />
      </Field>
      <Field label="角色" labelWidth={72} hint="保存后在列表「更多 - 分配角色」里勾选，避免新建时角色接口尚未返回用户 id。">
        <Input value={user?.roleNames || '保存后分配'} disabled />
      </Field>
      <Field label="状态" labelWidth={72} hint="账号停用后仍可查看历史数据，但无法登录。批量导入的账号请勿手工修改登录名。">
        <div className="flex h-8 items-center gap-5">
          <Checkbox
            checked={form.status === '0'}
            onChange={() => setForm((f) => ({ ...f, status: '0' }))}
            label="正常"
          />
          <Checkbox
            checked={form.status === '1'}
            onChange={() => setForm((f) => ({ ...f, status: '1' }))}
            label="停用"
          />
        </div>
      </Field>
    </Modal>
  )
}
