import { useEffect, useMemo, useState } from 'react'
import { Copy } from 'lucide-react'
import { Page, PageHeader, Button, Tag, Modal, Field, Input, Select, SearchInput, Checkbox, ElIcon, toast } from '@/ui'
import { menuListApi, menuAddApi, menuEditApi, menuDeleteApi, menuDetailApi } from '@/api/system'

const TYPE_META = {
  M: { label: '目录', tone: 'primary', icon: 'Folder' },
  C: { label: '菜单', tone: 'info', icon: 'Document' },
  F: { label: '按钮', tone: 'default', icon: 'Key' },
}

const TYPE_OPTIONS = [
  { label: '目录', value: 'M' },
  { label: '菜单', value: 'C' },
  { label: '按钮', value: 'F' },
]

const FILTER_TYPE_OPTIONS = [{ label: '全部类型', value: '' }, ...TYPE_OPTIONS]

const EMPTY_FORM = {
  name: '',
  type: 'M',
  parentId: 0,
  path: '',
  perm: '',
  icon: '',
  orderNum: 1,
  status: '0',
  visible: '0',
}

/** 后端 menu/list 是扁平结构，这里按 parentId 组装成页面树并按排序号排列，父级缺失的孤儿节点挂在根级 */
const buildTree = (list) => {
  const map = new Map()
  list.forEach((m) => {
    map.set(Number(m.menuId), {
      id: m.menuId,
      parentId: m.parentId,
      name: m.menuName || '',
      type: m.menuType || 'C',
      path: m.path || '',
      perm: m.perms || '',
      icon: m.icon || '',
      orderNum: m.orderNum ?? 0,
      visible: m.visible ?? '0',
      status: m.status ?? '0',
      raw: m,
      children: [],
    })
  })
  const roots = []
  map.forEach((node) => {
    const parent = map.get(Number(node.parentId))
    if (parent && parent.id !== node.id) parent.children.push(node)
    else roots.push(node)
  })
  const sortNodes = (nodes) => {
    nodes.sort((a, b) => (Number(a.orderNum) || 0) - (Number(b.orderNum) || 0) || Number(a.id) - Number(b.id))
    nodes.forEach((n) => sortNodes(n.children))
  }
  sortNodes(roots)
  return roots
}

const flattenAll = (nodes = [], out = []) => {
  nodes.forEach((n) => {
    out.push(n)
    flattenAll(n.children || [], out)
  })
  return out
}

/** 默认展开所有目录节点，页面下的按钮保持收起 */
const defaultExpanded = (tree) => {
  const ids = new Set()
  const walk = (nodes) => {
    nodes.forEach((n) => {
      if (n.status === '1') return
      if (n.children?.length && n.type === 'M') ids.add(String(n.id))
      walk(n.children || [])
    })
  }
  walk(tree)
  return ids
}

/** 搜索/类型筛选：命中节点保留，并保留其全部祖先路径 */
const filterTree = (nodes, { kw, type, showDisabled }) => {
  const lower = kw.trim().toLowerCase()
  const walk = (list) => list
    .map((n) => {
      if (n.status === '1' && !showDisabled) return null
      const children = walk(n.children || [])
      const kwHit = !lower || [n.name, n.path, n.perm].some((v) => String(v || '').toLowerCase().includes(lower))
      const typeHit = !type || n.type === type
      if (kwHit && typeHit) return { ...n, children }
      if (children.length) return { ...n, children }
      return null
    })
    .filter(Boolean)
  return walk(nodes)
}

/** 把树按展开状态平铺成可见表格行 */
const flattenVisible = (nodes, expanded, forceOpen, level = 0, out = []) => {
  nodes.forEach((n) => {
    const hasChildren = n.children?.length > 0
    const isOpen = hasChildren && (forceOpen || expanded.has(String(n.id)))
    out.push({ node: n, level, hasChildren, isOpen })
    if (isOpen) flattenVisible(n.children, expanded, forceOpen, level + 1, out)
  })
  return out
}

/** 查找某节点的全部祖先链（含自身），用于保存或新增后自动展开 */
const findChain = (nodes, targetId, trail = []) => {
  for (const n of nodes) {
    const next = [...trail, String(n.id)]
    if (String(n.id) === String(targetId)) return next
    const hit = findChain(n.children || [], targetId, next)
    if (hit) return hit
  }
  return null
}

/** 统计节点自身及全部子孙的 menuId（编辑上级菜单时排除，避免成环） */
const collectSelfAndDescendants = (node, out = new Set()) => {
  if (!node) return out
  out.add(String(node.id))
  ;(node.children || []).forEach((c) => collectSelfAndDescendants(c, out))
  return out
}

const findNode = (nodes, id) => {
  for (const n of nodes) {
    if (String(n.id) === String(id)) return n
    const hit = findNode(n.children || [], id)
    if (hit) return hit
  }
  return null
}

export default function Menus() {
  const [flat, setFlat] = useState([])
  const [tree, setTree] = useState([])
  const [loading, setLoading] = useState(true)
  const [expanded, setExpanded] = useState(new Set())
  const [initialized, setInitialized] = useState(false)
  const [kw, setKw] = useState('')
  const [typeFilter, setTypeFilter] = useState('')
  const [showDisabled, setShowDisabled] = useState(false)
  const [open, setOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [editingDetail, setEditingDetail] = useState(null)
  const [form, setForm] = useState(EMPTY_FORM)
  const [saving, setSaving] = useState(false)
  const [removeTarget, setRemoveTarget] = useState(null)
  const [removing, setRemoving] = useState(false)

  const filtering = Boolean(kw.trim() || typeFilter)
  const filteredTree = useMemo(
    () => filterTree(tree, { kw, type: typeFilter, showDisabled }),
    [tree, kw, typeFilter, showDisabled]
  )
  const rows = useMemo(
    () => flattenVisible(filteredTree, expanded, filtering),
    [filteredTree, expanded, filtering]
  )
  const counts = useMemo(() => {
    const all = flattenAll(tree)
    return {
      total: all.length,
      M: all.filter((n) => n.type === 'M').length,
      C: all.filter((n) => n.type === 'C').length,
      F: all.filter((n) => n.type === 'F').length,
    }
  }, [tree])

  const load = async (expandId = null, keepExpanded = false) => {
    setLoading(true)
    try {
      const r = await menuListApi()
      const list = Array.isArray(r) ? r : r?.list || r?.rows || r?.data || []
      const nextTree = buildTree(list)
      setFlat(list)
      setTree(nextTree)
      if (!keepExpanded && !initialized) {
        setExpanded(defaultExpanded(nextTree))
        setInitialized(true)
      } else if (expandId != null) {
        const chain = findChain(nextTree, expandId) || []
        setExpanded((prev) => {
          const next = new Set(prev)
          chain.forEach((id) => next.add(id))
          return next
        })
      }
    } catch {
      setFlat([])
      setTree([])
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const toggle = (id) => {
    setExpanded((prev) => {
      const next = new Set(prev)
      const key = String(id)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  }

  const expandAll = () => setExpanded(new Set(flattenAll(tree).filter((n) => n.children?.length).map((n) => String(n.id))))
  const collapseAll = () => setExpanded(new Set())

  const nextOrderNum = (parentId) => {
    const siblings = flat.filter((m) => Number(m.parentId) === Number(parentId))
    return siblings.reduce((max, m) => Math.max(max, Number(m.orderNum) || 0), 0) + 1
  }

  const openCreate = (parent) => {
    let type = 'M'
    if (parent) {
      if (parent.type === 'M') type = 'C'
      else type = 'F'
    }
    setEditing(null)
    setEditingDetail(null)
    setForm({
      ...EMPTY_FORM,
      type,
      parentId: parent?.id ?? 0,
      orderNum: nextOrderNum(parent?.id ?? 0),
    })
    setOpen(true)
  }

  const openEdit = async (node) => {
    let d = node.raw
    if (!d) d = await menuDetailApi(node.id).catch(() => null)
    d = d?.data || d || {}
    setEditing(node)
    setEditingDetail(d)
    setForm({
      name: d.menuName || node.name,
      type: d.menuType || node.type,
      parentId: d.parentId ?? node.parentId ?? 0,
      path: d.path || '',
      perm: d.perms || '',
      icon: d.icon && d.icon !== '#' ? d.icon : '',
      orderNum: d.orderNum ?? node.orderNum ?? 0,
      status: d.status ?? '0',
      visible: d.visible ?? '0',
    })
    setOpen(true)
  }

  const confirmRemove = async () => {
    if (!removeTarget) return
    setRemoving(true)
    try {
      await menuDeleteApi(removeTarget.id)
      toast.success('菜单已删除')
      setRemoveTarget(null)
      await load(null, true)
    } catch {
      /* 请求层已提示 */
    } finally {
      setRemoving(false)
    }
  }

  const copyPerm = async (text) => {
    try {
      await navigator.clipboard.writeText(text)
      toast.success('已复制')
    } catch {
      toast.warning('复制失败')
    }
  }

  // 上级菜单候选：排除自身及子孙，按钮节点不作为上级；编辑旧数据时保留原父级
  const parentOptions = useMemo(() => {
    const exclude = editing ? collectSelfAndDescendants(findNode(tree, editing.id)) : new Set()
    const options = [{ label: '顶级', value: 0 }]
    const walk = (nodes, level) => {
      nodes.forEach((n) => {
        const isExcluded = exclude.has(String(n.id))
        const keepLegacyParent = editing && Number(n.id) === Number(editing.parentId) && n.type === 'F'
        if (!isExcluded && n.type !== 'F') {
          options.push({ label: `${'　'.repeat(level)}${n.name}`, value: Number(n.id) })
        } else if (!isExcluded && keepLegacyParent) {
          options.push({ label: `${'　'.repeat(level)}${n.name}`, value: Number(n.id) })
        }
        if (!isExcluded) walk(n.children || [], level + 1)
      })
    }
    walk(tree, 0)
    return options
  }, [tree, editing])

  const save = async () => {
    const name = form.name.trim()
    const perm = form.perm.trim()
    if (!name) return toast.warning('菜单名称不能为空')
    if (form.type === 'F' && !perm) return toast.warning('按钮权限标识不能为空')
    if (perm && !/^[A-Za-z0-9_:*.-]+$/.test(perm)) return toast.warning('权限标识格式不正确')
    const parentId = Number(form.parentId) || 0
    const parentNode = parentId ? findNode(tree, parentId) : null
    if (parentId && !parentNode) return toast.warning('上级菜单不存在')
    if (form.type === 'F') {
      if (!parentNode) return toast.warning('按钮必须挂在目录或菜单下')
      if (!['M', 'C'].includes(parentNode.type)) return toast.warning('按钮只能挂在目录或菜单下')
    } else if (parentNode && parentNode.type !== 'M') {
      return toast.warning('上级菜单只能选择目录')
    }
    setSaving(true)
    try {
      const base = editingDetail || {}
      const payload = {
        ...base,
        menuName: name,
        menuType: form.type,
        parentId,
        orderNum: Number(form.orderNum) || 0,
        path: form.type === 'F' ? '' : form.path.trim(),
        perms: form.type === 'M' ? '' : perm,
        icon: form.type === 'F' ? (base.icon || '#') : (form.icon.trim() || '#'),
        visible: form.type === 'F' ? (base.visible ?? '0') : form.visible,
        status: form.status || '0',
        isFrame: base.isFrame || '1',
        isCache: base.isCache || '0',
      }
      if (editing) {
        await menuEditApi({ ...payload, menuId: editing.id })
        toast.success('菜单已更新')
      } else {
        await menuAddApi(payload)
        toast.success('菜单已创建')
      }
      await load(parentId, true)
      if (parentId) setExpanded((prev) => new Set(prev).add(String(parentId)))
      setOpen(false)
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  const setField = (key, value) => setForm((f) => ({ ...f, [key]: value }))

  return (
    <Page>
      <PageHeader
        title="菜单管理"
        extra={<Button variant="primary" iconName="Plus" onClick={() => openCreate(null)}>新增菜单</Button>}
      />

      <div className="mt-3 pm-card overflow-hidden">
        <div className="flex flex-wrap items-center gap-2 border-b border-line-3 px-4 py-3">
          <SearchInput
            value={kw}
            onChange={setKw}
            placeholder="搜索"
            className="w-[260px]"
          />
          <Select
            value={typeFilter}
            onChange={setTypeFilter}
            options={FILTER_TYPE_OPTIONS}
            clearable={false}
            className="w-[120px]"
          />
          <Checkbox label="显示停用" checked={showDisabled} onChange={(e) => setShowDisabled(Boolean(e?.target?.checked ?? e))} />
          <span className="ml-1 text-xs text-ink-4">
            共 <span className="tabular-nums text-ink-2">{counts.total}</span> 个节点 · 目录 {counts.M} · 菜单 {counts.C} · 按钮 {counts.F}
          </span>
          <div className="ml-auto flex items-center gap-1.5">
            <Button size="sm" onClick={expandAll} disabled={filtering}>展开全部</Button>
            <Button size="sm" onClick={collapseAll} disabled={filtering}>收起全部</Button>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="pm-table" style={{ minWidth: 1160 }}>
            <thead>
              <tr>
                <th>菜单名称</th>
                <th style={{ width: 80 }}>类型</th>
                <th style={{ width: 180 }}>路由地址</th>
                <th style={{ width: 230 }}>权限标识</th>
                <th style={{ width: 70, textAlign: 'right' }}>排序</th>
                <th style={{ width: 80 }}>状态</th>
                <th style={{ width: 80 }}>显示</th>
                <th style={{ width: 90, textAlign: 'right' }}>授权角色</th>
                <th style={{ width: 200, textAlign: 'right' }}>操作</th>
              </tr>
            </thead>
            <tbody>
              {rows.map(({ node, level, hasChildren, isOpen }) => {
                const meta = TYPE_META[node.type] || TYPE_META.C
                return (
                  <tr key={node.id}>
                    <td style={{ paddingLeft: 12 + level * 20 }}>
                      <div className="flex items-center gap-2">
                        {hasChildren ? (
                          <button
                            type="button"
                            onClick={() => toggle(node.id)}
                            disabled={filtering}
                            title={isOpen ? '收起' : '展开'}
                            className="flex h-5 w-5 items-center justify-center rounded text-ink-3 hover:bg-surface-hover hover:text-ink-1 disabled:cursor-default disabled:opacity-60"
                          >
                            <ElIcon name="ArrowDown" size={13} className={isOpen ? 'rotate-90 transition-transform' : 'transition-transform'} />
                          </button>
                        ) : (
                          <span className="inline-block h-5 w-5" />
                        )}
                        <ElIcon name={meta.icon} size={15} className="text-ink-3" />
                        <span className={node.status === '1' ? 'text-ink-4' : 'text-ink-1'}>{node.name}</span>
                      </div>
                    </td>
                    <td><Tag tone={meta.tone}>{meta.label}</Tag></td>
                    <td><span className="font-mono text-[13px] text-ink-3">{node.path || '—'}</span></td>
                    <td>
                      {node.perm ? (
                        <span className="inline-flex items-center gap-1">
                          <span className="font-mono text-[13px] text-ink-3">{node.perm}</span>
                          <button
                            type="button"
                            onClick={() => copyPerm(node.perm)}
                            title="复制权限标识"
                            className="flex h-5 w-5 items-center justify-center rounded text-ink-4 hover:bg-surface-hover hover:text-ink-1"
                          >
                            <Copy size={12} />
                          </button>
                        </span>
                      ) : (
                        <span className="text-ink-4">—</span>
                      )}
                    </td>
                    <td className="text-right tabular-nums text-ink-3">{node.orderNum ?? 0}</td>
                    <td><Tag tone={node.status === '1' ? 'default' : 'success'} dot>{node.status === '1' ? '停用' : '正常'}</Tag></td>
                    <td><Tag tone={node.visible === '1' ? 'default' : 'success'}>{node.visible === '1' ? '隐藏' : '显示'}</Tag></td>
                    <td className="text-right tabular-nums text-ink-2">{node.raw?.roleCount ?? 0}</td>
                    <td className="text-right">
                      <div className="flex justify-end gap-0.5">
                        {node.type !== 'F' && (
                          <Button variant="text" size="sm" iconName="Plus" onClick={() => openCreate(node)}>添加下级</Button>
                        )}
                        <Button variant="text" size="sm" iconName="Edit" onClick={() => openEdit(node)}>编辑</Button>
                        <Button variant="text" size="sm" iconName="Delete" className="text-danger hover:bg-danger-bg" onClick={() => setRemoveTarget(node)}>删除</Button>
                      </div>
                    </td>
                  </tr>
                )
              })}
              {!loading && rows.length === 0 && (
                <tr>
                  <td colSpan={9} className="py-10 text-center text-[13px] text-ink-4">暂无菜单数据</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? '编辑菜单' : '新增菜单'}
        width={580}
        footer={
          <>
            <Button onClick={() => setOpen(false)}>取消</Button>
            <Button variant="primary" onClick={save} loading={saving}>保存</Button>
          </>
        }
      >
        <div className="grid grid-cols-2 gap-x-4">
          <Field label="上级菜单" labelWidth={88}>
            <Select
              value={Number(form.parentId) || 0}
              onChange={(v) => setField('parentId', Number(v) || 0)}
              options={parentOptions}
              clearable={false}
            />
          </Field>
          <Field label="菜单类型" labelWidth={80}>
            <Select
              value={form.type}
              onChange={(v) => setField('type', v)}
              options={TYPE_OPTIONS}
              clearable={false}
            />
          </Field>
        </div>
        <Field label="菜单名称" required labelWidth={88}>
          <Input
            value={form.name}
            onChange={(e) => setField('name', e.target.value)}
          />
        </Field>
        {form.type !== 'F' && (
          <Field label="路由地址" labelWidth={88}>
            <Input
              value={form.path}
              onChange={(e) => setField('path', e.target.value)}
            />
          </Field>
        )}
        {form.type !== 'M' && (
          <Field label="权限标识" required={form.type === 'F'} labelWidth={88}>
            <Input
              value={form.perm}
              onChange={(e) => setField('perm', e.target.value)}
            />
          </Field>
        )}
        {form.type !== 'F' && (
          <Field label="图标" labelWidth={88}>
            <Input
              value={form.icon}
              onChange={(e) => setField('icon', e.target.value)}
            />
          </Field>
        )}
        <div className="grid grid-cols-2 gap-x-4">
          <Field label="排序" labelWidth={88}>
            <Input
              type="number"
              value={form.orderNum}
              onChange={(e) => setField('orderNum', e.target.value)}
            />
          </Field>
          <Field label="状态" labelWidth={80}>
            <Select
              value={form.status}
              onChange={(v) => setField('status', v)}
              options={[{ label: '正常', value: '0' }, { label: '停用', value: '1' }]}
              clearable={false}
            />
          </Field>
        </div>
        {form.type !== 'F' && (
          <Field label="显示" labelWidth={88}>
            <Select
              value={form.visible}
              onChange={(v) => setField('visible', v)}
              options={[{ label: '显示', value: '0' }, { label: '隐藏', value: '1' }]}
              clearable={false}
            />
          </Field>
        )}
      </Modal>

      <Modal
        open={Boolean(removeTarget)}
        onClose={() => setRemoveTarget(null)}
        title="删除菜单"
        width={420}
        footer={
          <>
            <Button onClick={() => setRemoveTarget(null)}>取消</Button>
            <Button variant="danger" onClick={confirmRemove} loading={removing}>删除</Button>
          </>
        }
      >
        <div className="py-1 text-[13px] text-ink-2">删除「{removeTarget?.name}」？</div>
      </Modal>
    </Page>
  )
}