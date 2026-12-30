import { useEffect, useMemo, useState } from 'react'
import { Button, Checkbox, ElIcon, SearchInput, Select, Tag } from '@/ui'

const TYPE_META = {
  M: { label: '目录', tone: 'primary', icon: 'Folder' },
  C: { label: '菜单', tone: 'info', icon: 'Document' },
  F: { label: '按钮', tone: 'default', icon: 'Key' },
}

const TYPE_OPTIONS = [
  { label: '全部类型', value: '' },
  { label: '目录', value: 'M' },
  { label: '菜单', value: 'C' },
  { label: '按钮', value: 'F' },
]

/** 按 parentId 组装菜单树，与菜单管理页保持一致的排序和孤儿节点处理 */
export function buildMenuTreeForPermission(list = []) {
  const map = new Map()
  list.forEach((m) => {
    const id = m.menuId ?? m.id
    map.set(Number(id), {
      id: String(id),
      parentId: String(m.parentId ?? 0),
      name: m.menuName ?? m.label ?? '',
      type: m.menuType ?? 'C',
      path: m.path || '',
      perm: m.perms || '',
      orderNum: Number(m.orderNum) || 0,
      status: String(m.status ?? '0'),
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
    nodes.sort((a, b) => a.orderNum - b.orderNum || Number(a.id) - Number(b.id))
    nodes.forEach((n) => sortNodes(n.children))
  }
  sortNodes(roots)
  return roots
}

/** 收集节点自身及全部子孙 id */
function collectSubtree(node, out = []) {
  out.push(String(node.id))
  ;(node.children || []).forEach((c) => collectSubtree(c, out))
  return out
}

/** 某个节点在给定集合下是否完全勾选 */
function isFullyChecked(node, set) {
  if (!set.has(String(node.id))) return false
  if (!node.children?.length) return true
  return node.children.every((c) => isFullyChecked(c, set))
}

/** 某个节点是否存在部分勾选 */
function isPartialChecked(node, set) {
  if (isFullyChecked(node, set)) return false
  if (set.has(String(node.id))) return true
  return (node.children || []).some((c) => isFullyChecked(c, set) || isPartialChecked(c, set))
}

/** 规范化勾选状态：只补齐“子节点全部勾选”的父节点，保留后端已有但部分勾选的父节点记录 */
export function normalizeCheckedTree(tree, checkedKeys = []) {
  const set = new Set(checkedKeys.map(String))
  const walk = (nodes) => {
    nodes.forEach((n) => {
      if (n.children?.length) {
        walk(n.children)
        if (n.children.every((c) => isFullyChecked(c, set))) set.add(String(n.id))
      }
    })
  }
  walk(tree)
  return [...set]
}

/** 保存时补齐所有已勾选节点的祖先目录/菜单 id，避免只保存按钮导致父级缺失 */
export function collectCheckedMenuIds(tree, checkedKeys = []) {
  const set = new Set(checkedKeys.map(String))
  const result = new Set()
  const walk = (nodes, ancestors = []) => {
    nodes.forEach((n) => {
      const id = String(n.id)
      const next = [...ancestors, id]
      if (set.has(id)) {
        next.forEach((v) => result.add(Number(v)))
      }
      walk(n.children || [], next)
    })
  }
  walk(tree)
  return [...result]
}

/** 默认展开所有目录节点，页面下的按钮保持收起 */
function defaultExpanded(tree) {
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

/** 关键字/类型筛选：命中节点保留，并保留祖先路径 */
function filterTree(nodes, { kw, type, showDisabled }) {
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

export default function MenuPermissionTree({ tree, checked, onChange }) {
  const [kw, setKw] = useState('')
  const [typeFilter, setTypeFilter] = useState('')
  const [showDisabled, setShowDisabled] = useState(false)
  const [expanded, setExpanded] = useState(new Set())

  useEffect(() => {
    setExpanded(defaultExpanded(tree))
  }, [tree])

  const filtering = Boolean(kw.trim() || typeFilter)
  const checkedSet = useMemo(() => new Set(checked.map(String)), [checked])
  const parentMap = useMemo(() => {
    const map = new Map()
    const walk = (nodes, parentId = null) => {
      nodes.forEach((n) => {
        map.set(String(n.id), parentId == null ? null : parentId)
        walk(n.children || [], String(n.id))
      })
    }
    walk(tree)
    return map
  }, [tree])
  const filteredTree = useMemo(
    () => filterTree(tree, { kw, type: typeFilter, showDisabled }),
    [tree, kw, typeFilter, showDisabled],
  )

  const countStats = useMemo(() => {
    let total = 0
    let selected = 0
    const walk = (nodes) => {
      nodes.forEach((n) => {
        total += 1
        if (isFullyChecked(n, checkedSet)) selected += 1
        walk(n.children || [])
      })
    }
    walk(tree)
    return { total, selected }
  }, [tree, checkedSet])

  const toggle = (node) => {
    const next = new Set(checkedSet)
    const ids = collectSubtree(node)
    const full = isFullyChecked(node, checkedSet)
    if (full) {
      ids.forEach((id) => next.delete(id))
    } else {
      ids.forEach((id) => next.add(id))
    }
    // 自底向上刷新祖先：全部子节点勾选时补齐父节点，取消后无任何勾选子孙则清理父节点
    const findNodeById = (nodes, targetId) => {
      for (const n of nodes) {
        if (String(n.id) === String(targetId)) return n
        const hit = findNodeById(n.children || [], targetId)
        if (hit) return hit
      }
      return null
    }
    let parentId = parentMap.get(String(node.id))
    while (parentId) {
      const parent = findNodeById(tree, parentId)
      if (!parent) break
      const children = parent.children || []
      if (children.every((c) => isFullyChecked(c, next))) {
        next.add(String(parent.id))
      } else if (full && !children.some((c) => isFullyChecked(c, next) || isPartialChecked(c, next))) {
        next.delete(String(parent.id))
      }
      parentId = parentMap.get(String(parent.id))
    }
    onChange(normalizeCheckedTree(tree, [...next]))
  }

  const expandAll = () => {
    const ids = new Set()
    const walk = (nodes) => {
      nodes.forEach((n) => {
        if (n.children?.length) ids.add(String(n.id))
        walk(n.children || [])
      })
    }
    walk(tree)
    setExpanded(ids)
  }

  const toggleExpand = (id) => {
    setExpanded((prev) => {
      const next = new Set(prev)
      const key = String(id)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  }

  const renderNodes = (nodes, level = 0) => nodes.map((n) => {
    const open = !filtering && expanded.has(String(n.id))
    const hasChildren = n.children?.length > 0
    const meta = TYPE_META[n.type] || TYPE_META.C
    const full = isFullyChecked(n, checkedSet)
    const partial = isPartialChecked(n, checkedSet)
    return (
      <div key={n.id}>
        <div
          className="flex min-h-[32px] items-center gap-2 rounded px-2 py-1 hover:bg-surface-subtle"
          style={{ paddingLeft: 8 + level * 18 }}
        >
          {hasChildren ? (
            <button
              type="button"
              onClick={() => toggleExpand(n.id)}
              disabled={filtering}
              title={open ? '收起' : '展开'}
              className="flex h-5 w-5 shrink-0 items-center justify-center rounded text-ink-3 hover:bg-surface-hover hover:text-ink-1 disabled:cursor-default disabled:opacity-60"
            >
              <ElIcon name="ArrowDown" size={13} className={open || filtering ? 'rotate-90 transition-transform' : 'transition-transform'} />
            </button>
          ) : (
            <span className="inline-block h-5 w-5 shrink-0" />
          )}
          <Checkbox
            checked={full}
            indeterminate={partial}
            onChange={() => toggle(n)}
          />
          <ElIcon name={meta.icon} size={14} className="shrink-0 text-ink-3" />
          <span className={`min-w-0 truncate text-[13px] ${n.status === '1' ? 'text-ink-4' : 'text-ink-1'}`}>
            {n.name}
          </span>
          {n.status === '1' && <Tag tone="default">停用</Tag>}
          <span className="ml-auto shrink-0 truncate pl-3 font-mono text-2xs text-ink-4" title={n.perm || n.path}>
            {n.perm || n.path || '—'}
          </span>
        </div>
        {hasChildren && (open || filtering) && renderNodes(n.children, level + 1)}
      </div>
    )
  })

  return (
    <div>
      <div className="mb-2 flex flex-wrap items-center gap-1.5">
        <SearchInput value={kw} onChange={setKw} placeholder="搜索" className="w-[180px]" />
        <Select
          value={typeFilter}
          onChange={setTypeFilter}
          options={TYPE_OPTIONS}
          clearable={false}
          className="w-[110px]"
        />
        <Checkbox
          label="显示停用"
          checked={showDisabled}
          onChange={(e) => setShowDisabled(Boolean(e?.target?.checked ?? e))}
        />
        <span className="ml-1 text-xs text-ink-4">
          已选 <span className="tabular-nums text-ink-2">{countStats.selected}</span> / {countStats.total}
        </span>
        <div className="ml-auto flex items-center gap-1.5">
          <Button size="sm" onClick={expandAll} disabled={filtering}>展开全部</Button>
          <Button size="sm" onClick={() => setExpanded(new Set())} disabled={filtering}>收起全部</Button>
        </div>
      </div>
      <div className="max-h-[460px] overflow-auto rounded border border-line-2 p-1">
        {filteredTree.length ? renderNodes(filteredTree) : (
          <p className="py-8 text-center text-sm text-ink-4">暂无菜单数据</p>
        )}
      </div>
    </div>
  )
}