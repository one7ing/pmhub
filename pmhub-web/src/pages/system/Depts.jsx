import { useEffect, useMemo, useState } from 'react'
import { Plus, Building2, ChevronRight, ChevronDown, Users2, ChevronsUpDown, ChevronsDownUp } from 'lucide-react'
import {
  Page,
  PageHeader,
  Button,
  DataTable,
  Tag,
  Modal,
  Field,
  Input,
  Select,
  SearchInput,
  toast,
} from '@/ui'
import { deptListApi, deptAddApi, deptEditApi, deptDeleteApi, deptDetailApi, deptExcludeApi } from '@/api/system'

/** 后端 /dept/list 返回扁平列表，这里按 parentId 组装成树，同级按 orderNum、deptId 排序 */
const buildTree = (list = []) => {
  const map = new Map(list.map((d) => [String(d.deptId), { ...d, children: [] }]))
  const roots = []
  map.forEach((node) => {
    const parent = map.get(String(node.parentId))
    if (parent && parent !== node) parent.children.push(node)
    else roots.push(node)
  })
  const sortNodes = (nodes) => {
    nodes.sort((a, b) => (Number(a.orderNum) || 0) - (Number(b.orderNum) || 0) || Number(a.deptId) - Number(b.deptId))
    nodes.forEach((n) => sortNodes(n.children))
  }
  sortNodes(roots)
  return roots
}

/** 把树平铺成带层级与是否含子节点的表格行 */
const flatten = (nodes = [], level = 0, out = []) => {
  nodes.forEach((n) => {
    out.push({ ...n, level, hasChildren: n.children?.length > 0 })
    if (n.children?.length) flatten(n.children, level + 1, out)
  })
  return out
}

/** 统计节点自身及全部子孙的 deptId，供上级部门下拉排除使用 */
const collectSelfAndDescendants = (node, out = new Set()) => {
  if (!node) return out
  out.add(String(node.deptId))
  ;(node.children || []).forEach((c) => collectSelfAndDescendants(c, out))
  return out
}

/** 按关键字裁剪树：命中节点保留，并保留其所有祖先路径 */
const filterTree = (nodes, kw) => {
  if (!kw) return nodes
  const lower = kw.toLowerCase()
  const walk = (list) => list
    .map((n) => {
      const children = walk(n.children || [])
      const hit = String(n.deptName || '').toLowerCase().includes(lower)
      if (hit || children.length) return { ...n, children }
      return null
    })
    .filter(Boolean)
  return walk(nodes)
}

/** 默认展开根节点与一级部门，首次进入即可看到两级结构 */
const defaultExpanded = (roots) => {
  const ids = new Set()
  const walk = (nodes, level) => {
    nodes.forEach((n) => {
      if (n.children?.length && level <= 1) ids.add(String(n.deptId))
      if (n.children?.length) walk(n.children, level + 1)
    })
  }
  walk(roots, 0)
  return ids
}

/** 在原始树里找某个节点的祖先链（含自身），用于保存后自动展开上级 */
const findChain = (roots, targetId, trail = []) => {
  for (const n of roots) {
    const next = [...trail, String(n.deptId)]
    if (String(n.deptId) === String(targetId)) return next
    const hit = findChain(n.children || [], targetId, next)
    if (hit) return hit
  }
  return null
}

/** 名称关键字高亮，保留原始大小写 */
function Highlight({ text, kw }) {
  const source = String(text || '')
  const key = kw.trim()
  if (!key) return source
  const idx = source.toLowerCase().indexOf(key.toLowerCase())
  if (idx < 0) return source
  return (
    <>
      {source.slice(0, idx)}
      <mark className="rounded bg-warning-bg px-0.5 text-warning">{source.slice(idx, idx + key.length)}</mark>
      {source.slice(idx + key.length)}
    </>
  )
}

export default function Depts() {
  const [raw, setRaw] = useState([])
  const [loading, setLoading] = useState(true)
  const [expanded, setExpanded] = useState(new Set())
  const [initialized, setInitialized] = useState(false)
  const [kw, setKw] = useState('')
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState(null)
  const [editing, setEditing] = useState(null)
  const [parentOptions, setParentOptions] = useState([])
  const [saving, setSaving] = useState(false)

  const tree = useMemo(() => buildTree(raw), [raw])
  const rootNode = tree[0] || null
  const rootId = rootNode?.deptId ?? null
  const searching = Boolean(kw.trim())

  // 搜索时展示裁剪后的整棵树；平时仅展开已展开节点的子级
  const rows = useMemo(() => {
    if (searching) return flatten(filterTree(tree, kw.trim()))
    const visible = []
    const walk = (nodes, level) => {
      nodes.forEach((n) => {
        const hasChildren = n.children?.length > 0
        visible.push({ ...n, level, hasChildren })
        if (hasChildren && expanded.has(String(n.deptId))) walk(n.children, level + 1)
      })
    }
    walk(tree, 0)
    return visible
  }, [tree, expanded, kw, searching])

  const toggle = (id) => {
    setExpanded((prev) => {
      const next = new Set(prev)
      const key = String(id)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  }

  const expandAll = () => setExpanded(new Set(flatten(tree).filter((n) => n.hasChildren).map((n) => String(n.deptId))))
  const collapseAll = () => setExpanded(new Set())

  const load = async (preferredExpandId = null, keepExpanded = false) => {
    setLoading(true)
    try {
      const r = await deptListApi({})
      const list = Array.isArray(r) ? r : r?.data || []
      const nextTree = buildTree(list)
      setRaw(list)
      if (!keepExpanded && !initialized) {
        setExpanded(defaultExpanded(nextTree))
        setInitialized(true)
      } else if (preferredExpandId) {
        const chain = findChain(nextTree, preferredExpandId) || []
        setExpanded((prev) => {
          const next = new Set(prev)
          chain.forEach((id) => next.add(id))
          return next
        })
      }
    } catch {
      setRaw([])
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const loadParentOptions = async (deptId) => {
    try {
      const r = deptId ? await deptExcludeApi(deptId) : await deptListApi({})
      const list = Array.isArray(r) ? r : r?.data || r?.rows || []
      setParentOptions(flatten(buildTree(list)))
    } catch {
      setParentOptions(flatten(tree))
    }
  }

  const openCreate = (parent = null) => {
    const parentId = parent?.deptId ?? rootId
    setEditing(null)
    setForm({ deptName: '', deptId: '', parentId, leader: '', orderNum: 1, status: '0' })
    loadParentOptions()
    setOpen(true)
  }

  const openEdit = async (dept) => {
    const detail = await deptDetailApi(dept.deptId).catch(() => dept)
    const d = detail?.data || detail || dept
    setEditing(d)
    setForm({
      deptName: d.deptName || '',
      deptId: d.deptId || '',
      parentId: d.parentId ?? 0,
      leader: d.leader || '',
      orderNum: Number(d.orderNum) || 0,
      status: d.status || '0',
    })
    loadParentOptions(d.deptId)
    setOpen(true)
  }

  const save = async () => {
    if (!form?.deptName?.trim()) return toast.warning('部门名称不能为空')
    const parentId = form.parentId ?? rootId
    if (parentId == null) return toast.warning('请选择上级部门')
    setSaving(true)
    try {
      const payload = {
        deptName: form.deptName.trim(),
        parentId,
        leader: (form.leader || '').trim(),
        orderNum: Number(form.orderNum) || 0,
        status: form.status || '0',
      }
      if (editing) {
        await deptEditApi({ ...editing, ...payload })
        toast.success('部门信息已保存')
      } else {
        await deptAddApi(payload)
        toast.success('部门已创建')
      }
      setOpen(false)
      await load(parentId, true)
      setExpanded((prev) => new Set(prev).add(String(parentId)))
    } catch {
      /* 请求层已提示错误 */
    } finally {
      setSaving(false)
    }
  }

  const remove = async (d) => {
    if (!confirm(`删除部门「${d.deptName}」？存在下级或成员时后端会拒绝。`)) return
    try {
      await deptDeleteApi(d.deptId)
      toast.success('已删除')
      await load(null, true)
    } catch {
      /* 请求层已提示错误 */
    }
  }

  // 编辑时上级部门下拉需排除自身及全部子孙，避免成环
  const excludeIds = useMemo(() => {
    if (!editing) return new Set()
    const node = flatten(tree).find((n) => String(n.deptId) === String(editing.deptId))
    const full = node ? { ...node, children: node.children || [] } : null
    return collectSelfAndDescendants(full)
  }, [editing, tree])

  const isEditingRoot = Boolean(editing && rootId != null && String(editing.deptId) === String(rootId))

  return (
    <Page>
      <PageHeader
        title="部门管理"
        description="部门树用于组织归属与数据范围判定：项目经理看本部门，部门负责人看本部门及审批，管理层看全公司。"
        extra={<Button variant="primary" icon={Plus} onClick={() => openCreate()}>新增部门</Button>}
      />

      <div className="mt-3 pm-card overflow-hidden">
        <div className="flex flex-wrap items-center gap-2 border-b border-line-3 px-4 py-3">
          <SearchInput
            value={kw}
            onChange={setKw}
            placeholder="搜索部门名称"
            className="w-[240px]"
          />
          <span className="text-xs text-ink-4">
            {searching ? `找到 ${rows.length} 个相关部门` : `共 ${raw.length} 个部门`}
          </span>
          <div className="ml-auto flex items-center gap-1.5">
            <Button size="sm" icon={ChevronsUpDown} onClick={expandAll} disabled={searching}>展开全部</Button>
            <Button size="sm" icon={ChevronsDownUp} onClick={collapseAll} disabled={searching}>收起全部</Button>
          </div>
        </div>
        <DataTable
          data={rows}
          loading={loading}
          rowKey="deptId"
          fixed
          emptyText={searching ? '没有匹配的部门' : '暂无部门数据'}
          columns={[
            {
              key: 'deptName', title: '部门名称', width: 380,
              render: (d) => (
                <div className="flex items-center" style={{ paddingLeft: d.level * 24 }}>
                  {d.hasChildren ? (
                    <button
                      type="button"
                      onClick={() => toggle(d.deptId)}
                      disabled={searching}
                      title={expanded.has(String(d.deptId)) ? '收起下级' : '展开下级'}
                      className="mr-1 flex h-5 w-5 items-center justify-center rounded text-ink-3 hover:bg-surface-hover hover:text-ink-1 disabled:cursor-default disabled:opacity-60"
                    >
                      {searching || expanded.has(String(d.deptId))
                        ? <ChevronDown size={14} />
                        : <ChevronRight size={14} />}
                    </button>
                  ) : (
                    <span className="mr-1 inline-block h-5 w-5" />
                  )}
                  <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded bg-surface-subtle text-ink-2">
                    <Building2 size={15} />
                  </span>
                  <span className="ml-2.5 truncate text-ink-1">
                    <Highlight text={d.deptName} kw={kw} />
                  </span>
                  {d.hasChildren && (
                    <span className="ml-2 rounded bg-surface-subtle px-1.5 py-0.5 text-2xs text-ink-4">
                      {d.children.length} 个下级
                    </span>
                  )}
                </div>
              ),
            },
            { key: 'leader', title: '负责人', width: 140, render: (d) => <span className="text-ink-2">{d.leader || '—'}</span> },
            { key: 'orderNum', title: '排序', width: 80, align: 'right', render: (d) => <span className="tabular-nums text-ink-3">{d.orderNum ?? 0}</span> },
            { key: 'userCount', title: '成员数', width: 110, align: 'right', render: (d) => <span className="inline-flex items-center gap-1.5 tabular-nums"><Users2 size={14} className="text-ink-3" />{d.userCount ?? 0}</span> },
            {
              key: 'status', title: '状态', width: 90,
              render: (d) => <Tag tone={d.status === '1' ? 'default' : 'success'} dot>{d.status === '1' ? '停用' : '正常'}</Tag>,
            },
            {
              key: 'op', title: '操作', width: 220, align: 'right',
              render: (d) => {
                const isRoot = rootId != null && String(d.deptId) === String(rootId)
                return (
                  <div className="flex justify-end gap-1">
                    <Button variant="text" onClick={() => openEdit(d)}>编辑</Button>
                    <Button variant="text" onClick={() => openCreate(d)}>添加下级</Button>
                    {!isRoot && (
                      <Button variant="text" className="text-danger hover:bg-danger-bg" onClick={() => remove(d)}>删除</Button>
                    )}
                  </div>
                )
              },
            },
          ]}
        />
      </div>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? '编辑部门' : '新增部门'}
        subtitle="部门信息会同步到成员管理、审批数据范围与项目归属。"
        width={560}
        footer={
          <>
            <Button onClick={() => setOpen(false)}>取消</Button>
            <Button variant="primary" loading={saving} onClick={save}>保存</Button>
          </>
        }
      >
        {form && (
          <>
            <Field label="上级部门" labelWidth={88} hint={isEditingRoot ? '根节点不支持调整上级部门' : undefined}>
              <Select
                value={form.parentId}
                onChange={(v) => setForm((f) => ({ ...f, parentId: v }))}
                options={parentOptions
                  .filter((r) => Number(r.deptId) !== Number(form.deptId) && !excludeIds.has(String(r.deptId)))
                  .map((r) => ({ label: `${'　'.repeat(r.level)}${r.deptName}`, value: r.deptId }))}
                placeholder="请选择上级部门"
                searchable
                disabled={isEditingRoot}
              />
            </Field>
            <Field label="部门名称" required labelWidth={88}>
              <Input
                value={form.deptName}
                onChange={(e) => setForm((f) => ({ ...f, deptName: e.target.value }))}
                placeholder="例如：质量保障部"
              />
            </Field>
            <div className="grid grid-cols-2 gap-5">
              <Field label="负责人" labelWidth={88}>
                <Input
                  value={form.leader}
                  onChange={(e) => setForm((f) => ({ ...f, leader: e.target.value }))}
                  placeholder="填写真实负责人姓名"
                />
              </Field>
              <Field label="排序" labelWidth={88} hint="同级内数字越小越靠前">
                <Input
                  type="number"
                  value={form.orderNum}
                  onChange={(e) => setForm((f) => ({ ...f, orderNum: e.target.value }))}
                />
              </Field>
            </div>
            <div className="grid grid-cols-2 gap-5">
              <Field label="部门编号" labelWidth={88} hint={editing ? '编号创建后不可修改' : '保存后自动生成'}>
                <Input value={form.deptId || ''} disabled placeholder="自动生成" />
              </Field>
              <Field label="状态" labelWidth={88}>
                <Select
                  value={form.status}
                  onChange={(v) => setForm((f) => ({ ...f, status: v }))}
                  options={[{ label: '正常', value: '0' }, { label: '停用', value: '1' }]}
                  clearable={false}
                />
              </Field>
            </div>
          </>
        )}
      </Modal>
    </Page>
  )
}