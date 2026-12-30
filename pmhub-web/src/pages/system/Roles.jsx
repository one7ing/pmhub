import { useEffect, useState } from 'react'
import { Plus, Users2, Pencil, Trash2, ChevronRight, UserPlus, UserMinus } from 'lucide-react'
import { Page, PageHeader, Button, DataTable, Tag, Modal, Field, Input, Select, Textarea, toast, Checkbox, SearchInput, Tabs, EntityIcon } from '@/ui'
import { roleListApi, roleAddApi, roleEditApi, roleDeleteApi, roleChangeStatusApi, roleDataScopeApi, roleDeptTreeApi, roleMenuTreeApi, roleAllocatedUsersApi, roleUnallocatedUsersApi, roleCancelUserApi, roleCancelAllApi, roleSelectAllApi, roleExportApi, menuListApi } from '@/api/system'
import { downloadFromApi } from '@/lib/download'
import ExportButton from '@/components/file/ExportButton'
import { getRoleIcon } from '@/lib/roleAppearance'
import MenuPermissionTree, { buildMenuTreeForPermission, collectCheckedMenuIds, normalizeCheckedTree } from '@/components/MenuPermissionTree'

const SCOPE = { 1: '全部数据', 2: '自定义部门', 3: '本部门', 4: '本部门及以下', 5: '仅本人' }

function RoleIcon({ role }) {
  return (
    <EntityIcon
      icon={getRoleIcon(role)}
      tone="blue"
      size={30}
      radius={8}
      title={role.roleName}
    />
  )
}

export default function Roles() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [open, setOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [menuRole, setMenuRole] = useState(null)
  const [scopeRole, setScopeRole] = useState(null)
  const [memberRole, setMemberRole] = useState(null)
  const [statusPending, setStatusPending] = useState(null)

  const load = () => {
    setLoading(true)
    roleListApi({ pageNum: 1, pageSize: 100 })
      .then((r) => setRows(r?.list || r?.rows || []))
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  const toggleStatus = async (role) => {
    if (statusPending) return
    const nextStatus = role.status === '0' ? '1' : '0'
    setStatusPending(role.roleId)
    try {
      await roleChangeStatusApi({ roleId: role.roleId, status: nextStatus })
      setRows((list) => list.map((item) => (item.roleId === role.roleId ? { ...item, status: nextStatus } : item)))
      toast.success('状态已更新')
    } finally {
      setStatusPending(null)
    }
  }

  return (
    <Page>
      <PageHeader
        title="角色管理"
        description="角色决定可见菜单与数据范围；审批链路上的节点也按角色判断。"
        extra={(
          <>
            <ExportButton action={() => roleExportApi({})} successText="导出任务已创建，可在任务中心查看/下载">导出</ExportButton>
            <Button variant="primary" icon={Plus} onClick={() => { setEditing(null); setOpen(true) }}>新增角色</Button>
          </>
        )}
      />

      <div className="mt-3 pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey="roleId"
          minWidth={1040}
          columns={[
            {
              key: 'roleName', title: '角色',
              render: (r) => (
                <div className="flex items-center gap-2.5">
                  <RoleIcon role={r} />
                  <div className="min-w-0">
                    <p className="font-medium text-ink-1">{r.roleName}</p>
                    {r.roleKey && <p className="mt-0.5 font-mono text-2xs text-ink-4">{r.roleKey}</p>}
                  </div>
                </div>
              ),
            },
            { key: 'roleSort', title: '排序', width: 80, align: 'right' },
            { key: 'dataScope', title: '数据范围', width: 120, render: (r) => <Tag tone={r.dataScope === '1' ? 'primary' : 'default'}>{SCOPE[r.dataScope] || '—'}</Tag> },
            { key: 'userCount', title: '用户数', width: 100, align: 'right', render: (r) => <span className="inline-flex items-center gap-1 tabular-nums"><Users2 size={12} className="text-ink-4" />{r.userCount ?? 0}</span> },
            { key: 'status', title: '状态', width: 90, render: (r) => <Tag tone={r.status === '0' ? 'success' : 'default'} dot>{r.status === '0' ? '正常' : '停用'}</Tag> },
            { key: 'remark', title: '说明', render: (r) => <span className="block max-w-[170px] truncate text-xs text-ink-3" title={r.remark || ''}>{r.remark || '—'}</span> },
            {
              key: 'op', title: '操作', width: 320, align: 'right',
              render: (r) => (
                <div className="flex justify-end gap-0.5">
                  <Button variant="text" onClick={() => { setEditing(r); setOpen(true) }}>编辑</Button>
                  <Button variant="text" onClick={() => setMenuRole(r)}>菜单权限</Button>
                  <Button variant="text" onClick={() => setMemberRole(r)}>成员</Button>
                  <Button variant="text" disabled={statusPending === r.roleId} onClick={() => toggleStatus(r)}>{statusPending === r.roleId ? '处理中…' : (r.status === '0' ? '停用' : '启用')}</Button>
                  <Button variant="text" onClick={() => setScopeRole(r)}>数据范围</Button>
                  <Button
                    variant="text"
                    className="text-danger hover:bg-danger-bg"
                    onClick={async () => {
                      if (!confirm(`删除角色「${r.roleName}」？`)) return
                      await roleDeleteApi(r.roleId)
                      toast.success('已删除')
                      load()
                    }}
                  >
                    删除
                  </Button>
                </div>
              ),
            },
          ]}
        />
      </div>

      <RoleModal open={open} role={editing} onClose={() => setOpen(false)} onDone={() => { setOpen(false); load() }} />
      <MenuPermissionModal role={menuRole} onClose={() => setMenuRole(null)} onDone={() => setMenuRole(null)} />
      <DataScopeModal role={scopeRole} onClose={() => setScopeRole(null)} onDone={() => { setScopeRole(null); load() }} />
      <RoleMembersModal role={memberRole} onClose={() => setMemberRole(null)} />
    </Page>
  )
}

const EMPTY_ROLE_FORM = { roleName: '', roleKey: '', roleSort: 1, dataScope: '3', status: '0', remark: '' }

function RoleModal({ open, role, onClose, onDone }) {
  const [form, setForm] = useState(EMPTY_ROLE_FORM)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm(role ? { ...EMPTY_ROLE_FORM, ...role } : { ...EMPTY_ROLE_FORM })
  }, [open, role])

  const submit = async () => {
    if (!form.roleName || !form.roleKey) return toast.warning('角色名称和权限字符必填')
    setSaving(true)
    try {
      if (role) await roleEditApi(form)
      else await roleAddApi(form)
      toast.success('已保存')
      onDone?.()
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={role ? '编辑角色' : '新增角色'}
      width={520}
      footer={
        <>
          <Button onClick={onClose}>取消</Button>
          <Button variant="primary" loading={saving} onClick={submit}>保存</Button>
        </>
      }
    >
      <Field label="角色名称" required labelWidth={80}>
        <Input value={form.roleName} onChange={(e) => setForm((f) => ({ ...f, roleName: e.target.value }))} placeholder="例如：部门评审专家" />
      </Field>
      <Field label="权限字符" required labelWidth={80} hint="用于后端 @RequiresPermissions 判定">
        <Input value={form.roleKey} onChange={(e) => setForm((f) => ({ ...f, roleKey: e.target.value }))} placeholder="例如：college_reviewer" />
      </Field>
      <div className="grid grid-cols-2 gap-4">
        <Field label="排序" labelWidth={80}>
          <Input type="number" value={form.roleSort} onChange={(e) => setForm((f) => ({ ...f, roleSort: Number(e.target.value) }))} />
        </Field>
        <Field label="数据范围" labelWidth={80}>
          <Select
            value={form.dataScope}
            onChange={(v) => setForm((f) => ({ ...f, dataScope: v }))}
            options={[
              { label: '全部数据', value: '1' },
              { label: '自定义部门', value: '2' },
              { label: '本部门', value: '3' },
              { label: '本部门及以下', value: '4' },
              { label: '仅本人', value: '5' },
            ]}
            clearable={false}
          />
        </Field>
      </div>
      <Field label="说明" labelWidth={80} vertical>
        <Textarea rows={3} value={form.remark} onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))} placeholder="这个角色能做什么" />
      </Field>
    </Modal>
  )
}


/** 角色菜单树接口兜底：把嵌套的 { id, label, children } 转成扁平结构 */
function flattenRoleMenuTree(nodes = [], parentId = '0', out = []) {
  nodes.forEach((n) => {
    out.push({
      menuId: n.id,
      parentId,
      menuName: n.label,
      menuType: n.menuType || 'C',
      path: n.path || '',
      perms: n.perms || '',
      status: n.status ?? '0',
    })
    flattenRoleMenuTree(n.children || [], n.id, out)
  })
  return out
}

function CheckTree({ nodes = [], checked = [], onToggle, level = 0 }) {
  return (
    <div>
      {nodes.map((n) => (
        <div key={n.id}>
          <label className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 hover:bg-surface-subtle" style={{ paddingLeft: 8 + level * 18 }}>
            <Checkbox checked={checked.includes(String(n.id))} onChange={() => onToggle(String(n.id))} />
            <span className="text-sm text-ink-2">{n.label}</span>
          </label>
          {n.children?.length > 0 && <CheckTree nodes={n.children} checked={checked} onToggle={onToggle} level={level + 1} />}
        </div>
      ))}
    </div>
  )
}

function MenuPermissionModal({ role, onClose, onDone }) {
  const [tree, setTree] = useState([])
  const [checked, setChecked] = useState([])
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!role) return undefined
    let cancelled = false
    setLoading(true)
    setTree([])
    setChecked([])
    Promise.all([
      roleMenuTreeApi(role.roleId),
      menuListApi().catch(() => null),
    ]).then(([roleTree, menuRes]) => {
      if (cancelled) return
      const menuList = Array.isArray(menuRes) ? menuRes : menuRes?.list || menuRes?.rows || []
      const flat = menuList.length ? menuList : flattenRoleMenuTree(roleTree?.menus || [])
      const nextTree = buildMenuTreeForPermission(flat)
      setTree(nextTree)
      setChecked(normalizeCheckedTree(nextTree, roleTree?.checkedKeys || []))
    }).catch(() => {
      if (cancelled) return
      setTree([])
      setChecked([])
    }).finally(() => {
      if (!cancelled) setLoading(false)
    })
    return () => { cancelled = true }
  }, [role])

  return (
    <Modal
      open={!!role}
      onClose={onClose}
      title={`菜单权限 · ${role?.roleName || ''}`}
      width={720}
      footer={(
        <>
          <Button onClick={onClose}>取消</Button>
          <Button
            variant="primary"
            loading={saving}
            disabled={loading}
            onClick={async () => {
              setSaving(true)
              try {
                await roleEditApi({ ...role, menuIds: collectCheckedMenuIds(tree, checked) })
                toast.success('菜单权限已保存')
                onDone()
              } finally {
                setSaving(false)
              }
            }}
          >
            保存
          </Button>
        </>
      )}
    >
      {loading ? (
        <p className="py-10 text-center text-sm text-ink-4">正在加载…</p>
      ) : (
        <MenuPermissionTree tree={tree} checked={checked} onChange={setChecked} />
      )}
    </Modal>
  )
}

function DataScopeModal({ role, onClose, onDone }) {
  const [tree, setTree] = useState([])
  const [checked, setChecked] = useState([])
  const [scope, setScope] = useState(role?.dataScope || '3')
  const [saving, setSaving] = useState(false)
  useEffect(() => {
    if (!role) return
    setScope(role.dataScope || '3')
    roleDeptTreeApi(role.roleId).then((r) => {
      setTree(r?.depts || [])
      setChecked((r?.checkedKeys || []).map(String))
    }).catch(() => { setTree([]); setChecked([]) })
  }, [role])
  const toggle = (id) => setChecked((v) => (v.includes(id) ? v.filter((x) => x !== id) : [...v, id]))
  return (
    <Modal open={!!role} onClose={onClose} title={`数据范围 · ${role?.roleName || ''}`} width={620}
      footer={<><Button onClick={onClose}>取消</Button><Button variant="primary" loading={saving} onClick={async () => {
        setSaving(true)
        try {
          await roleDataScopeApi({ ...role, dataScope: scope, deptIds: checked.map(Number) })
          toast.success('数据范围已保存'); onDone()
        } finally { setSaving(false) }
      }}>保存</Button></>}>
      <Field label="范围">
        <Select value={scope} onChange={setScope} clearable={false} options={[
          { label: '全部数据', value: '1' },
          { label: '自定义部门', value: '2' },
          { label: '本部门', value: '3' },
          { label: '本部门及以下', value: '4' },
          { label: '仅本人', value: '5' },
        ]} className="w-[200px]" />
      </Field>
      {scope === '2' && (
        <div className="max-h-[420px] overflow-auto rounded border border-line-2 p-2">
          {tree.length ? <CheckTree nodes={tree} checked={checked} onToggle={toggle} /> : <p className="py-6 text-center text-sm text-ink-4">暂无部门数据</p>}
        </div>
      )}
    </Modal>
  )
}

function RoleMembersModal({ role, onClose }) {
  const [tab, setTab] = useState('allocated')
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [kw, setKw] = useState('')
  const [selected, setSelected] = useState([])
  const [loading, setLoading] = useState(true)

  const load = async (which = tab) => {
    if (!role) return
    setLoading(true)
    setSelected([])
    try {
      const api = which === 'allocated' ? roleAllocatedUsersApi : roleUnallocatedUsersApi
      const r = await api({ roleId: role.roleId, pageNum: page, pageSize: 10, userName: kw })
      setRows(r?.rows || r?.list || [])
      setTotal(Number(r?.total || 0))
    } catch { setRows([]) } finally { setLoading(false) }
  }
  useEffect(() => { if (role) { setPage(1); load(tab) } }, [role, tab])
  useEffect(() => { if (role) load(tab) }, [page])

  const act = async (kind, userIds) => {
    const ids = Array.isArray(userIds) ? userIds : [userIds]
    try {
      if (kind === 'cancel') await roleCancelUserApi({ roleId: role.roleId, userId: ids[0] })
      else if (kind === 'cancelAll') await roleCancelAllApi(role.roleId, ids)
      else await roleSelectAllApi(role.roleId, ids)
      toast.success('成员分配已更新')
      load(tab)
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <Modal open={!!role} onClose={onClose} title={`角色成员 · ${role?.roleName || ''}`} width={760} footer={<Button onClick={onClose}>关闭</Button>}>
      <Tabs items={[{ key: 'allocated', label: '已分配' }, { key: 'unallocated', label: '未分配' }]} value={tab} onChange={setTab} />
      <div className="mt-3 flex items-center gap-2">
        <SearchInput value={kw} onChange={setKw} onKeyDown={(e) => e.key === 'Enter' && load(tab)} placeholder="账号 / 昵称" className="w-[200px]" />
        <Button size="sm" onClick={() => load(tab)}>查询</Button>
        <Button size="sm" disabled={!selected.length} className="ml-auto" onClick={async () => {
          if (!confirm(`${tab === 'allocated' ? '取消分配' : '分配'}选中的 ${selected.length} 个用户？`)) return
          await act(tab === 'allocated' ? 'cancelAll' : 'selectAll', selected)
        }}>{tab === 'allocated' ? '批量取消' : '批量分配'}</Button>
      </div>
      <div className="mt-3 max-h-[380px] overflow-auto pm-card">
        <DataTable data={rows} loading={loading} rowKey="userId" selectable selectedKeys={selected} onSelectionChange={setSelected}
          columns={[
            { key: 'nickName', title: '用户', render: (u) => <div><p className="text-ink-1">{u.nickName}</p><p className="font-mono text-2xs text-ink-4">{u.userName}</p></div> },
            { key: 'dept', title: '部门', render: (u) => <span className="text-xs text-ink-3">{u.dept?.deptName || u.deptName || '—'}</span> },
            { key: 'status', title: '状态', width: 80, render: (u) => <Tag tone={u.status === '0' ? 'success' : 'default'}>{u.status === '0' ? '正常' : '停用'}</Tag> },
            { key: 'op', title: '', width: 90, align: 'right', render: (u) => <Button variant="text" onClick={() => act(tab === 'allocated' ? 'cancel' : 'select', u.userId)}>{tab === 'allocated' ? '移除' : '分配'}</Button> },
          ]}
        />
      </div>
    </Modal>
  )
}
