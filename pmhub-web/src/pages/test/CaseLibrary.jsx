import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  ArrowDown,
  ArrowUp,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Copy,
  Download,
  FolderPlus,
  Pencil,
  Plus,
  RefreshCw,
  Trash2,
  Upload,
} from 'lucide-react'
import {
  Button,
  Checkbox,
  ConfirmModal,
  DataTable,
  Dropdown,
  Empty,
  Field,
  IconButton,
  Input,
  Modal,
  Page,
  Pagination,
  SearchInput,
  Segmented,
  Select,
  Tag,
  Tabs,
  Textarea,
  toast,
} from '@/ui'
import {
  testCaseBatchApi,
  testCaseCopyApi,
  testCaseDeleteApi,
  testCaseDetailApi,
  testCaseExportApi,
  testCaseImportApi,
  testCaseImportTemplateApi,
  testCasePageApi,
  testCaseSaveApi,
  testLibraryDetailApi,
  testLibraryListApi,
  testModuleDeleteApi,
  testModuleMoveApi,
  testModuleSaveApi,
  testModuleTreeApi,
  testPlanPageApi,
} from '@/api/test'
import { projectAllApi } from '@/api/project'
import { useAuthStore } from '@/store/auth'
import { RichTextEditor, RichTextView, WorkItemPickerModal } from './components'
import {
  CASE_TYPE,
  CASE_TYPE_OPTIONS,
  PRIORITY,
  PRIORITY_OPTIONS,
  fmtTime,
  workItemStatusName,
  workItemPriorityName,
} from './shared.jsx'

const LAYOUT_KEY = 'pmhub:test-case-layout'

const STEP_EMPTY = () => [{ action: '', expected: '' }]

/** 把模块树拍平成带层级的列表，供下拉选择使用 */
function flattenModules(nodes = [], depth = 0, out = []) {
  nodes.forEach((n) => {
    out.push({ ...n, depth })
    if (n.children?.length) flattenModules(n.children, depth + 1, out)
  })
  return out
}

function findSiblings(nodes = [], parentId) {
  if (!parentId) return nodes
  for (const n of nodes) {
    if (n.id === parentId) return n.children || []
    const found = findSiblings(n.children || [], parentId)
    if (found.length || (n.children || []).some((c) => c.id === parentId)) return found
  }
  return []
}

function ModuleTreeNode({ node, depth, activeId, expanded, onToggle, onSelect, onAction }) {
  const isOpen = expanded[node.id] !== false
  const hasChildren = node.children?.length > 0
  return (
    <div>
      <div
        className={`group flex h-8 items-center gap-0.5 rounded pr-1 ${
          activeId === node.id ? 'bg-brand-50 text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
        }`}
        style={{ paddingLeft: depth * 12 }}
      >
        <button
          type="button"
          className="flex h-6 w-5 shrink-0 items-center justify-center text-ink-4"
          onClick={() => hasChildren && onToggle(node.id)}
        >
          {hasChildren ? (
            isOpen ? <ChevronDown size={13} /> : <ChevronRight size={13} />
          ) : (
            <span className="w-[13px]" />
          )}
        </button>
        <button
          type="button"
          onClick={() => onSelect(node.id)}
          className={`flex h-8 min-w-0 flex-1 items-center gap-1 text-left text-[13px] ${
            activeId === node.id ? 'font-medium' : ''
          }`}
        >
          <span className="truncate">{node.name}</span>
          <span className="shrink-0 text-2xs tabular-nums text-ink-4">({Number(node.caseCount || 0)})</span>
        </button>
        <span className="hidden shrink-0 items-center gap-0.5 group-hover:flex">
          <IconButton icon={Plus} size={20} tip="新建子模块" onClick={() => onAction('addChild', node)} />
          <IconButton icon={Pencil} size={20} tip="编辑模块" onClick={() => onAction('edit', node)} />
          <IconButton icon={ArrowUp} size={20} tip="上移" onClick={() => onAction('up', node)} />
          <IconButton icon={ArrowDown} size={20} tip="下移" onClick={() => onAction('down', node)} />
          <IconButton icon={Trash2} size={20} tip="删除模块" onClick={() => onAction('delete', node)} />
        </span>
      </div>
      {hasChildren && isOpen && (
        <div>
          {node.children.map((c) => (
            <ModuleTreeNode
              key={c.id}
              node={c}
              depth={depth + 1}
              activeId={activeId}
              expanded={expanded}
              onToggle={onToggle}
              onSelect={onSelect}
              onAction={onAction}
            />
          ))}
        </div>
      )}
    </div>
  )
}

/** 用例库详情：左侧功能模块树 + 用例列表 + 右侧详情面板 */
export default function CaseLibrary() {
  const { libId } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)

  const [libraries, setLibraries] = useState([])
  const [libDetail, setLibDetail] = useState(null)
  const [tree, setTree] = useState({ totalCount: 0, unassignedCount: 0, modules: [] })
  const [expanded, setExpanded] = useState({})

  const [moduleId, setModuleId] = useState(null)
  const [includeSub, setIncludeSub] = useState(true)
  const [priority, setPriority] = useState(null)
  const [caseType, setCaseType] = useState(null)
  const [sort, setSort] = useState('updatedTime')
  const [keyword, setKeyword] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [selectedKeys, setSelectedKeys] = useState([])
  const [layout, setLayout] = useState(() => window.localStorage.getItem(LAYOUT_KEY) || 'panel')

  const [activeCaseId, setActiveCaseId] = useState(null)
  const [detailCase, setDetailCase] = useState(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailModalOpen, setDetailModalOpen] = useState(false)

  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [picker, setPicker] = useState(null)
  const [deletingCase, setDeletingCase] = useState(null)

  const [moduleModal, setModuleModal] = useState(null)
  const [savingModule, setSavingModule] = useState(false)
  const [deletingModule, setDeletingModule] = useState(null)

  const [batchModal, setBatchModal] = useState(null)
  const [batchTarget, setBatchTarget] = useState('')
  const [batchLibs, setBatchLibs] = useState([])
  const [batchModules, setBatchModules] = useState([])
  const [batchPlans, setBatchPlans] = useState([])
  const [batchProjects, setBatchProjects] = useState([])
  const [batchProjectId, setBatchProjectId] = useState('')
  const [batchRunning, setBatchRunning] = useState(false)
  const [confirmBatchDelete, setConfirmBatchDelete] = useState(false)

  const importInputRef = useRef(null)

  useEffect(() => {
    window.localStorage.setItem(LAYOUT_KEY, layout)
  }, [layout])

  const loadLibraries = useCallback(() => {
    testLibraryListApi()
      .then((r) => setLibraries(Array.isArray(r) ? r : []))
      .catch(() => setLibraries([]))
  }, [])

  const loadLibrary = useCallback(() => {
    if (!libId) return
    testLibraryDetailApi(libId)
      .then((r) => setLibDetail(r || null))
      .catch(() => setLibDetail(null))
  }, [libId])

  const loadTree = useCallback(() => {
    if (!libId) return
    testModuleTreeApi(libId)
      .then((r) => setTree({ totalCount: r?.totalCount || 0, unassignedCount: r?.unassignedCount || 0, modules: r?.modules || [] }))
      .catch(() => setTree({ totalCount: 0, unassignedCount: 0, modules: [] }))
  }, [libId])

  const loadCases = useCallback(() => {
    if (!libId) return
    setLoading(true)
    testCasePageApi({
      pageNum: page,
      pageSize,
      libraryId: libId,
      moduleId: moduleId || undefined,
      includeSub: includeSub ? true : undefined,
      priority: priority || undefined,
      caseType: caseType || undefined,
      keyword: appliedKeyword || undefined,
      sort,
    })
      .then((r) => {
        const list = r?.list || []
        setRows(list)
        setTotal(Number(r?.total || 0))
      })
      .catch(() => {
        setRows([])
        setTotal(0)
      })
      .finally(() => setLoading(false))
  }, [libId, page, pageSize, moduleId, includeSub, priority, caseType, appliedKeyword, sort])

  useEffect(() => {
    loadLibraries()
  }, [loadLibraries])

  useEffect(() => {
    setModuleId(null)
    setActiveCaseId(null)
    setDetailCase(null)
    setSelectedKeys([])
    setPage(1)
    loadLibrary()
    loadTree()
  }, [libId, loadLibrary, loadTree])

  useEffect(() => {
    loadCases()
  }, [loadCases])

  // 详情面板默认选中第一行；列表刷新后当前用例不在本页则回到第一行
  useEffect(() => {
    if (layout !== 'panel') return
    if (!rows.length) {
      setActiveCaseId(null)
      setDetailCase(null)
      return
    }
    if (!activeCaseId || !rows.some((r) => r.id === activeCaseId)) {
      setActiveCaseId(rows[0].id)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rows, layout])

  useEffect(() => {
    if (!activeCaseId) return
    setDetailLoading(true)
    testCaseDetailApi(activeCaseId)
      .then((c) => setDetailCase(c || null))
      .catch(() => setDetailCase(null))
      .finally(() => setDetailLoading(false))
  }, [activeCaseId])

  const flatModules = useMemo(() => flattenModules(tree.modules || []), [tree])
  const moduleOptions = useMemo(
    () => flatModules.map((m) => ({ label: `${'　'.repeat(m.depth)}${m.name}`, value: m.id })),
    [flatModules]
  )

  const reloadAfterChange = () => {
    loadCases()
    loadTree()
    loadLibrary()
  }

  // ---------------------------- 模块 ----------------------------
  const openAddRoot = () => setModuleModal({ id: '', name: '', parentId: null, sortNo: null })

  const handleModuleAction = (action, node) => {
    if (action === 'addChild') setModuleModal({ id: '', name: '', parentId: node.id, sortNo: null })
    if (action === 'edit') setModuleModal({ id: node.id, name: node.name, parentId: node.parentId || null, sortNo: node.sortNo })
    if (action === 'delete') setDeletingModule(node)
    if (action === 'up' || action === 'down') {
      const siblings = findSiblings(tree.modules || [], node.parentId || null)
      const idx = siblings.findIndex((s) => s.id === node.id)
      const target = action === 'up' ? idx - 1 : idx + 1
      if (target < 0 || target >= siblings.length) return
      const other = siblings[target]
      Promise.all([
        testModuleMoveApi({ id: node.id, parentId: node.parentId || null, sortNo: target + 1 }),
        testModuleMoveApi({ id: other.id, parentId: other.parentId || null, sortNo: idx + 1 }),
      ])
        .then(() => loadTree())
        .catch(() => {})
    }
  }

  const saveModule = async () => {
    if (!moduleModal?.name?.trim()) return toast.warning('请填写模块名称')
    setSavingModule(true)
    try {
      await testModuleSaveApi({
        id: moduleModal.id || undefined,
        libraryId: libId,
        parentId: moduleModal.parentId || null,
        name: moduleModal.name.trim(),
        sortNo: moduleModal.sortNo ?? undefined,
      })
      toast.success(moduleModal.id ? '模块已更新' : '模块已创建')
      setModuleModal(null)
      loadTree()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingModule(false)
    }
  }

  const removeModule = async () => {
    if (!deletingModule) return
    try {
      await testModuleDeleteApi(deletingModule.id)
      toast.success('模块已删除')
      if (moduleId === deletingModule.id) setModuleId(null)
      setDeletingModule(null)
      reloadAfterChange()
    } catch {
      /* 请求层已提示 */
    }
  }

  // ---------------------------- 用例详情与编辑 ----------------------------
  const openNewCase = () => {
    setEditing({
      id: '',
      libraryId: libId,
      moduleId: moduleId || null,
      title: '',
      priority: 'P2',
      caseType: 'FUNC',
      precondition: '',
      remark: '',
      maintainerId: user?.userId || null,
      maintainerName: user?.nickName || user?.userName || '',
      steps: STEP_EMPTY(),
      workItems: [],
      propertyValues: {},
      keepNext: false,
    })
  }

  const openEditCase = async (caseId) => {
    try {
      const c = await testCaseDetailApi(caseId)
      setEditing({
        id: c.id,
        libraryId: c.libraryId,
        moduleId: c.moduleId || null,
        title: c.title || '',
        priority: c.priority || 'P2',
        caseType: c.caseType || 'FUNC',
        precondition: c.precondition || '',
        remark: c.remark || '',
        maintainerId: c.maintainerId || null,
        maintainerName: c.maintainerName || '',
        steps: (c.steps || []).length ? c.steps.map((s) => ({ action: s.action || '', expected: s.expected || '' })) : STEP_EMPTY(),
        workItems: c.workItems || [],
        propertyValues: c.propertyValues || {},
        keepNext: false,
      })
    } catch {
      /* 请求层已提示 */
    }
  }

  const updateStep = (index, patch) =>
    setEditing((d) => ({ ...d, steps: d.steps.map((s, i) => (i === index ? { ...s, ...patch } : s)) }))

  const moveStepTo = (from, to) =>
    setEditing((d) => {
      if (to < 0 || to >= d.steps.length || from === to) return d
      const next = [...d.steps]
      const [item] = next.splice(from, 1)
      next.splice(to, 0, item)
      return { ...d, steps: next }
    })

  const saveCase = async () => {
    if (!editing.title.trim()) return toast.warning('请填写用例名称')
    if (!editing.maintainerName.trim()) return toast.warning('请填写维护人')
    setSaving(true)
    try {
      await testCaseSaveApi({
        id: editing.id || undefined,
        libraryId: editing.libraryId || libId,
        moduleId: editing.moduleId || null,
        title: editing.title.trim(),
        priority: editing.priority,
        caseType: editing.caseType,
        precondition: editing.precondition || '',
        remark: editing.remark || '',
        maintainerId: editing.maintainerId || undefined,
        maintainerName: editing.maintainerName.trim(),
        steps: editing.steps.map((s, i) => ({ stepNo: i + 1, action: s.action || '', expected: s.expected || '' })),
        workItemIds: (editing.workItems || []).map((w) => String(w.workItemId)),
        propertyValues: editing.propertyValues || {},
      })
      toast.success(editing.id ? '用例已更新' : '用例已创建')
      if (!editing.id && editing.keepNext) {
        setEditing((d) => ({
          ...d,
          id: '',
          title: '',
          precondition: '',
          remark: '',
          steps: STEP_EMPTY(),
          workItems: [],
          propertyValues: {},
        }))
      } else {
        setEditing(null)
      }
      reloadAfterChange()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  const copyCase = async (caseId) => {
    try {
      await testCaseCopyApi(caseId)
      toast.success('已复制用例')
      reloadAfterChange()
    } catch {
      /* 请求层已提示 */
    }
  }

  const removeCase = async () => {
    if (!deletingCase) return
    try {
      await testCaseDeleteApi(deletingCase.id)
      toast.success('用例已移入回收站')
      setDeletingCase(null)
      if (activeCaseId === deletingCase.id) setActiveCaseId(null)
      reloadAfterChange()
    } catch {
      /* 请求层已提示 */
    }
  }

  // 右侧面板上一条 / 下一条（按当前页列表顺序）
  const activeIndex = rows.findIndex((r) => r.id === activeCaseId)
  const gotoRow = (delta) => {
    const target = rows[activeIndex + delta]
    if (target) setActiveCaseId(target.id)
  }

  // ---------------------------- 批量 / 导入导出 ----------------------------
  const openBatch = async (mode) => {
    if (!selectedKeys.length) return
    setBatchTarget('')
    setBatchProjectId('')
    setBatchModal(mode)
    if (mode === 'move' || mode === 'copy') {
      if (mode === 'copy') {
        testLibraryListApi()
          .then((r) => setBatchLibs(Array.isArray(r) ? r : []))
          .catch(() => setBatchLibs([]))
      }
      testModuleTreeApi(libId)
        .then((r) => setBatchModules(r?.modules || []))
        .catch(() => setBatchModules([]))
    }
    if (mode === 'linkPlan') {
      projectAllApi()
        .then((r) => {
          const list = (r?.data || r || []).filter((p) => p.projectId || p.id)
          const mapped = list.map((p) => ({ ...p, projectId: p.projectId || p.id, projectName: p.projectName || p.name }))
          setBatchProjects(mapped)
          const first = mapped[0]
          if (first) {
            setBatchProjectId(String(first.projectId))
            testPlanPageApi({ projectId: first.projectId, pageNum: 1, pageSize: 100 })
              .then((res) => setBatchPlans(res?.list || []))
              .catch(() => setBatchPlans([]))
          }
        })
        .catch(() => setBatchProjects([]))
    }
  }

  const loadBatchPlans = (pid) => {
    setBatchProjectId(pid)
    setBatchTarget('')
    if (!pid) return
    testPlanPageApi({ projectId: pid, pageNum: 1, pageSize: 100 })
      .then((res) => setBatchPlans(res?.list || []))
      .catch(() => setBatchPlans([]))
  }

  const submitBatch = async () => {
    if (batchModal === 'move') {
      if (!batchTarget) return toast.warning('请选择目标模块')
      setBatchRunning(true)
      try {
        const r = await testCaseBatchApi({ action: 'MOVE', ids: selectedKeys, moduleId: batchTarget })
        toast.success(`移动完成：成功 ${r?.success || 0} 条${r?.skipped ? `，跳过 ${r.skipped} 条` : ''}`)
        setBatchModal(null)
        setSelectedKeys([])
        reloadAfterChange()
      } catch {
        /* 请求层已提示 */
      } finally {
        setBatchRunning(false)
      }
    }
    if (batchModal === 'copy') {
      if (!batchTarget) return toast.warning('请选择目标模块或「未分类」')
      setBatchRunning(true)
      try {
        const r = await testCaseBatchApi({
          action: 'COPY',
          ids: selectedKeys,
          libraryId: batchTargetLib,
          moduleId: batchTarget === '__none__' ? null : batchTarget,
        })
        toast.success(`复制完成：成功 ${r?.success || 0} 条`)
        setBatchModal(null)
        setSelectedKeys([])
        reloadAfterChange()
      } catch {
        /* 请求层已提示 */
      } finally {
        setBatchRunning(false)
      }
    }
    if (batchModal === 'linkPlan') {
      if (!batchTarget) return toast.warning('请选择测试计划')
      setBatchRunning(true)
      try {
        const r = await testCaseBatchApi({ action: 'LINK_PLAN', ids: selectedKeys, planId: batchTarget })
        toast.success(`已关联测试计划：成功 ${r?.success || 0} 条${r?.skipped ? `，跳过 ${r.skipped} 条` : ''}`)
        setBatchModal(null)
        setSelectedKeys([])
      } catch {
        /* 请求层已提示 */
      } finally {
        setBatchRunning(false)
      }
    }
  }

  const [batchTargetLib, setBatchTargetLib] = useState(libId)
  const [batchCopyModules, setBatchCopyModules] = useState([])
  useEffect(() => {
    if (batchModal !== 'copy' || !batchTargetLib) return
    testModuleTreeApi(batchTargetLib)
      .then((r) => setBatchCopyModules(r?.modules || []))
      .catch(() => setBatchCopyModules([]))
  }, [batchModal, batchTargetLib])

  const doExport = async (payload) => {
    try {
      await testCaseExportApi({ libraryId: libId, ...payload })
      toast.success('导出任务已创建，完成后可在任务中心下载')
    } catch {
      /* 请求层已提示 */
    }
  }

  const onImportFile = async (e) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    if (!/\.(xlsx|xls)$/i.test(file.name)) return toast.error('仅支持 .xls、.xlsx 格式文件')
    try {
      await testCaseImportApi(file, libId, moduleId || undefined)
      toast.success('导入任务已创建，完成后可在任务中心查看结果')
      loadTree()
      loadCases()
    } catch {
      /* 请求层已提示 */
    }
  }

  const downloadTemplate = async () => {
    try {
      const blob = await testCaseImportTemplateApi()
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = '用例导入模板.xlsx'
      a.click()
      URL.revokeObjectURL(url)
    } catch {
      /* 请求层已提示 */
    }
  }

  const customProperties = (libDetail?.propertyConfig?.properties || []).filter(
    (p) => p.systemFlag === 0 && p.enabled !== 0
  )

  const libraryName = libDetail?.library?.name || libraries.find((l) => l.id === libId)?.name || '用例库'
  const workItemsOfEditing = editing?.workItems || []
  const nonBugItems = workItemsOfEditing.filter((w) => w.workItemType !== 'BUG')
  const bugItems = workItemsOfEditing.filter((w) => w.workItemType === 'BUG')

  const renderDetailBody = (c, inModal = false) => {
    if (!c) return null
    return (
      <div className="space-y-4">
        <div className="flex flex-wrap items-center gap-1.5">
          <Tag tone={PRIORITY[c.priority]?.tone || 'default'}>{PRIORITY[c.priority]?.label || c.priority}</Tag>
          <Tag tone="info">{CASE_TYPE[c.caseType] || c.caseType}</Tag>
          {c.enabled === 0 && <Tag tone="default">已停用</Tag>}
          <span className="text-xs text-ink-4">维护人：{c.maintainerName || '—'}</span>
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">前置条件</p>
          <p className="whitespace-pre-wrap text-[13px] leading-6 text-ink-2">{c.precondition || '—'}</p>
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">操作步骤（{(c.steps || []).length}）</p>
          {(c.steps || []).length === 0 ? (
            <p className="text-[13px] text-ink-4">暂无步骤</p>
          ) : (
            <div className="overflow-hidden rounded-[8px] border border-line-3">
              <div className="grid grid-cols-[32px_1fr_1fr] gap-2 border-b border-line-3 bg-surface-subtle px-2 py-1.5 text-2xs text-ink-3">
                <span className="text-center">#</span>
                <span>步骤描述</span>
                <span>预期结果</span>
              </div>
              {c.steps.map((s, i) => (
                <div key={i} className="grid grid-cols-[32px_1fr_1fr] gap-2 border-b border-line-3 px-2 py-2 text-[13px] leading-5 text-ink-2 last:border-b-0">
                  <span className="text-center text-xs tabular-nums text-ink-4">{i + 1}</span>
                  <span className="whitespace-pre-wrap break-words">{s.action || '—'}</span>
                  <span className="whitespace-pre-wrap break-words">{s.expected || '—'}</span>
                </div>
              ))}
            </div>
          )}
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">备注</p>
          <RichTextView html={c.remark} emptyText="暂无备注" />
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">属性</p>
          <div className="grid grid-cols-2 gap-x-4 gap-y-1.5 text-[13px]">
            <span className="text-ink-3">所属模块：<span className="text-ink-1">{c.moduleName || '未分类'}</span></span>
            <span className="text-ink-3">所属用例库：<span className="text-ink-1">{libraryName}</span></span>
            <span className="text-ink-3">创建时间：<span className="text-ink-1">{fmtTime(c.createdTime)}</span></span>
            <span className="text-ink-3">更新时间：<span className="text-ink-1">{fmtTime(c.updatedTime)}</span></span>
            {customProperties.map((p) => (
              <span key={p.id} className="text-ink-3">
                {p.name}：<span className="text-ink-1">{c.propertyValues?.[p.id] || '—'}</span>
              </span>
            ))}
          </div>
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">关联工作项（{workItemsOfEditingOf(c).filter((w) => w.workItemType !== 'BUG').length}）</p>
          {workItemsOfEditingOf(c).filter((w) => w.workItemType !== 'BUG').length === 0 ? (
            <p className="text-[13px] text-ink-4">暂未关联工作项</p>
          ) : (
            <div className="space-y-1.5">
              {workItemsOfEditingOf(c)
                .filter((w) => w.workItemType !== 'BUG')
                .map((w) => (
                  <WorkItemRow key={w.workItemId} w={w} />
                ))}
            </div>
          )}
        </div>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-ink-1">关联缺陷（{workItemsOfEditingOf(c).filter((w) => w.workItemType === 'BUG').length}）</p>
          {workItemsOfEditingOf(c).filter((w) => w.workItemType === 'BUG').length === 0 ? (
            <p className="text-[13px] text-ink-4">暂未关联缺陷</p>
          ) : (
            <div className="space-y-1.5">
              {workItemsOfEditingOf(c)
                .filter((w) => w.workItemType === 'BUG')
                .map((w) => (
                  <WorkItemRow key={w.workItemId} w={w} />
                ))}
            </div>
          )}
        </div>
        {!inModal && (
          <div className="flex items-center gap-2 border-t border-line-3 pt-4">
            <Button size="sm" variant="default" icon={Pencil} onClick={() => openEditCase(c.id)}>
              编辑用例
            </Button>
            <Button size="sm" variant="default" icon={Copy} onClick={() => copyCase(c.id)}>
              复制
            </Button>
            <Button size="sm" variant="default" icon={Trash2} className="ml-auto" onClick={() => setDeletingCase(c)}>
              删除
            </Button>
          </div>
        )}
      </div>
    )
  }

  return (
    <Page>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <button
            type="button"
            className="text-[13px] text-ink-3 hover:text-brand-500"
            onClick={() => navigate('/test/cases')}
          >
            测试管理 / 用例
          </button>
          <span className="text-ink-5">/</span>
          <Select
            className="w-[280px]"
            value={libId}
            onChange={(v) => v && v !== libId && navigate(`/test/cases/${v}`)}
            options={libraries.map((l) => ({ label: l.name, value: l.id }))}
            placeholder="切换用例库"
            clearable={false}
          />
        </div>
        <Tabs
          bordered={false}
          value="case"
          onChange={(k) => k === 'setting' && navigate(`/test/cases/${libId}/settings/info`)}
          items={[
            { key: 'case', label: '用例' },
            { key: 'setting', label: '用例库设置' },
          ]}
        />
      </div>

      <div className="flex gap-4">
        {/* 左：功能模块树 */}
        <div className="w-[230px] shrink-0">
          <div className="rounded-[6px] border border-line-1 bg-surface-card">
            <div className="flex items-center justify-between border-b border-line-3 px-3 py-2">
              <span className="text-[13px] font-medium text-ink-1">功能模块</span>
              <IconButton icon={FolderPlus} size={24} tip="新建一级模块" onClick={openAddRoot} />
            </div>
            <div className="max-h-[calc(100vh-220px)] overflow-y-auto p-1">
              <button
                type="button"
                onClick={() => {
                  setModuleId(null)
                  setPage(1)
                }}
                className={`flex h-8 w-full items-center justify-between rounded px-2 text-left text-[13px] ${
                  moduleId === null ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
                }`}
              >
                <span>所有用例</span>
                <span className="text-2xs tabular-nums text-ink-4">{Number(tree.totalCount || 0)}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setModuleId('__none__')
                  setPage(1)
                }}
                className={`flex h-8 w-full items-center justify-between rounded px-2 text-left text-[13px] ${
                  moduleId === '__none__' ? 'bg-brand-50 font-medium text-brand-600' : 'text-ink-2 hover:bg-surface-hover'
                }`}
              >
                <span>无所属模块</span>
                <span className="text-2xs tabular-nums text-ink-4">{Number(tree.unassignedCount || 0)}</span>
              </button>
              <div className="my-1 border-t border-line-3" />
              {(tree.modules || []).map((m) => (
                <ModuleTreeNode
                  key={m.id}
                  node={m}
                  depth={0}
                  activeId={moduleId}
                  expanded={expanded}
                  onToggle={(id) => setExpanded((e) => ({ ...e, [id]: e[id] === false }))}
                  onSelect={(id) => {
                    setModuleId(id)
                    setPage(1)
                  }}
                  onAction={handleModuleAction}
                />
              ))}
              {(tree.modules || []).length === 0 && <p className="px-2 py-3 text-xs text-ink-4">还没有功能模块</p>}
            </div>
          </div>
        </div>

        {/* 中 + 右 */}
        <div className="min-w-0 flex-1">
          <div className="pm-card px-4 py-3">
            <div className="flex flex-wrap items-center gap-2">
              <Dropdown
                button={
                  <Button size="sm" variant="default" icon={Upload}>
                    导入用例
                  </Button>
                }
                items={[
                  { label: '导入 Excel', onClick: () => importInputRef.current?.click() },
                  { label: '下载导入模板', onClick: downloadTemplate },
                ]}
              />
              <input ref={importInputRef} type="file" accept=".xls,.xlsx" className="hidden" onChange={onImportFile} />
              <Dropdown
                button={
                  <Button size="sm" variant="default" icon={Download}>
                    导出用例
                  </Button>
                }
                items={[
                  { label: `导出选中用例（${selectedKeys.length}）`, disabled: !selectedKeys.length, onClick: () => doExport({ ids: selectedKeys }) },
                  { label: '导出全部用例（当前筛选）', onClick: () => doExport({ moduleId: moduleId || undefined, includeSub }) },
                ]}
              />
              <Button size="sm" icon={Plus} onClick={openNewCase}>
                新建用例
              </Button>
              {selectedKeys.length > 0 && (
                <div className="ml-1 flex items-center gap-1.5 rounded-[8px] border border-brand-300 bg-brand-50 px-2 py-1">
                  <span className="text-xs text-brand-600">已选 {selectedKeys.length} 条</span>
                  <Button size="xs" variant="default" onClick={() => openBatch('linkPlan')}>
                    关联测试计划
                  </Button>
                  <Button size="xs" variant="default" onClick={() => openBatch('move')}>
                    移动
                  </Button>
                  <Button size="xs" variant="default" onClick={() => openBatch('copy')}>
                    复制
                  </Button>
                  <Button size="xs" variant="default" onClick={() => setConfirmBatchDelete(true)}>
                    删除
                  </Button>
                  <Button size="xs" variant="ghost" onClick={() => setSelectedKeys([])}>
                    取消选择
                  </Button>
                </div>
              )}
              <div className="ml-auto flex flex-wrap items-center gap-2">
                <Segmented
                  size="sm"
                  value={layout}
                  onChange={setLayout}
                  options={[
                    { label: '详情', value: 'panel' },
                    { label: '表格', value: 'table' },
                  ]}
                />
                <Checkbox
                  checked={includeSub}
                  onChange={(v) => {
                    setIncludeSub(v)
                    setPage(1)
                  }}
                  label="含子模块"
                />
                <Select
                  className="w-[132px]"
                  size="sm"
                  value={sort}
                  onChange={(v) => setSort(v || 'updatedTime')}
                  options={[
                    { label: '按更新时间', value: 'updatedTime' },
                    { label: '按优先级', value: 'priority' },
                    { label: '按创建时间', value: 'createdTime' },
                  ]}
                  clearable={false}
                />
              </div>
            </div>

            <div className="mt-3 flex flex-wrap items-center gap-2">
              <SearchInput
                value={keyword}
                onChange={setKeyword}
                placeholder="搜索用例编号或名称，回车确认"
                className="w-[260px]"
                onClear={() => {
                  setAppliedKeyword('')
                  setPage(1)
                }}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    setAppliedKeyword(keyword.trim())
                    setPage(1)
                  }
                }}
              />
              <Select
                className="w-[124px]"
                size="sm"
                value={priority}
                onChange={(v) => {
                  setPriority(v)
                  setPage(1)
                }}
                options={PRIORITY_OPTIONS}
                placeholder="全部优先级"
              />
              <Select
                className="w-[116px]"
                size="sm"
                value={caseType}
                onChange={(v) => {
                  setCaseType(v)
                  setPage(1)
                }}
                options={CASE_TYPE_OPTIONS}
                placeholder="全部类型"
              />
              <span className="ml-auto text-xs text-ink-4">
                共 <span className="tabular-nums text-ink-2">{total}</span> 条用例
                {selectedKeys.length > 0 && <span>，已选择 <span className="tabular-nums text-brand-600">{selectedKeys.length}</span> 条</span>}
              </span>
            </div>
          </div>

          <div className={`mt-3 flex min-w-0 gap-3 ${layout === 'panel' ? 'items-start' : ''}`}>
            <div className={`min-w-0 ${layout === 'panel' ? 'flex-1' : 'w-full'}`}>
              <div className="pm-card overflow-hidden">
                <DataTable
                  data={rows}
                  loading={loading}
                  rowKey="id"
                  selectable
                  selectedKeys={selectedKeys}
                  onSelectionChange={setSelectedKeys}
                  onRowClick={(r) => {
                    setActiveCaseId(r.id)
                    if (layout === 'table') setDetailModalOpen(true)
                  }}
                  rowClassName={(r) => (layout === 'panel' && r.id === activeCaseId ? 'bg-brand-50/70' : '')}
                  columns={[
                    { key: 'caseNo', title: '编号', width: 88 },
                    {
                      key: 'title',
                      title: '用例名称',
                      ellipsis: true,
                      render: (r) => <span className="text-ink-1">{r.title}</span>,
                    },
                    {
                      key: 'priority',
                      title: '优先级',
                      width: 72,
                      render: (r) => <Tag tone={PRIORITY[r.priority]?.tone || 'default'}>{PRIORITY[r.priority]?.label || '—'}</Tag>,
                    },
                    {
                      key: 'caseType',
                      title: '类型',
                      width: 64,
                      render: (r) => <span className="text-ink-3">{CASE_TYPE[r.caseType] || '—'}</span>,
                    },
                    {
                      key: 'moduleId',
                      title: '所属模块',
                      width: 108,
                      ellipsis: true,
                      render: (r) => <span className="text-ink-3">{r.moduleName || '未分类'}</span>,
                    },
                    {
                      key: 'maintainerName',
                      title: '维护人',
                      width: 84,
                      ellipsis: true,
                      render: (r) => <span className="text-ink-3">{r.maintainerName || '—'}</span>,
                    },
                    {
                      key: 'updatedTime',
                      title: '更新时间',
                      width: 122,
                      render: (r) => <span className="text-xs tabular-nums text-ink-4">{fmtTime(r.updatedTime)}</span>,
                    },
                  ]}
                  emptyText="该条件下还没有用例，点「新建用例」开始"
                  footer={
                    <div className="px-3">
                      <Pagination
                        total={total}
                        page={page}
                        pageSize={pageSize}
                        onChange={setPage}
                        onPageSizeChange={(s) => {
                          setPageSize(s)
                          setPage(1)
                        }}
                      />
                    </div>
                  }
                />
              </div>
            </div>

            {layout === 'panel' && (
              <div className="w-[380px] shrink-0">
                <div className="pm-card sticky top-4 flex max-h-[calc(100vh-120px)] flex-col overflow-hidden">
                  {!activeCaseId || !detailCase ? (
                    <div className="px-4 py-12">
                      <Empty text={detailLoading ? '加载中…' : '在左侧列表选择一条用例查看详情'} />
                    </div>
                  ) : (
                    <>
                      <div className="flex items-center gap-1.5 border-b border-line-3 px-4 py-2.5">
                        <span className="text-[13px] font-semibold tabular-nums text-ink-1">{detailCase.caseNo}</span>
                        <span className="ml-auto text-xs text-ink-4">
                          {activeIndex + 1}/{rows.length}
                        </span>
                        <IconButton icon={ChevronLeft} size={24} tip="上一条" disabled={activeIndex <= 0} onClick={() => gotoRow(-1)} />
                        <IconButton
                          icon={ChevronRight}
                          size={24}
                          tip="下一条"
                          disabled={activeIndex < 0 || activeIndex >= rows.length - 1}
                          onClick={() => gotoRow(1)}
                        />
                        <IconButton icon={Copy} size={24} tip="复制用例" onClick={() => copyCase(detailCase.id)} />
                        <IconButton icon={RefreshCw} size={24} tip="刷新" onClick={() => testCaseDetailApi(detailCase.id).then(setDetailCase).catch(() => {})} />
                      </div>
                      <div className="min-h-0 flex-1 overflow-y-auto px-4 py-3">
                        <h3 className="mb-3 break-words text-[15px] font-semibold leading-6 text-ink-0">{detailCase.title}</h3>
                        {renderDetailBody(detailCase)}
                      </div>
                    </>
                  )}
                </div>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* 表格布局下查看用例详情 */}
      <Modal
        open={detailModalOpen && !!detailCase}
        onClose={() => setDetailModalOpen(false)}
        title={detailCase ? `${detailCase.caseNo} ${detailCase.title}` : '用例详情'}
        width={760}
        footer={
          detailCase ? (
            <>
              <Button variant="default" icon={Copy} onClick={() => copyCase(detailCase.id)}>
                复制
              </Button>
              <Button
                onClick={() => {
                  setDetailModalOpen(false)
                  openEditCase(detailCase.id)
                }}
              >
                编辑用例
              </Button>
            </>
          ) : null
        }
      >
        {detailCase && renderDetailBody(detailCase, true)}
      </Modal>

      {/* 新建 / 编辑用例弹窗 */}
      <Modal
        open={!!editing}
        onClose={() => setEditing(null)}
        title={editing?.id ? '编辑用例' : '新建用例'}
        width={1040}
        footer={
          <>
            {!editing?.id && (
              <label className="mr-auto flex cursor-pointer items-center gap-2 text-[13px] text-ink-2">
                <Checkbox
                  checked={!!editing?.keepNext}
                  onChange={(v) => setEditing((d) => ({ ...d, keepNext: v }))}
                />
                继续创建下一个
              </label>
            )}
            <Button variant="default" onClick={() => setEditing(null)}>
              取消
            </Button>
            <Button loading={saving} onClick={saveCase}>
              确定
            </Button>
          </>
        }
      >
        {editing && (
          <div className="flex gap-5">
            <div className="min-w-0 flex-1">
              <div className="mb-4 flex items-end gap-3">
                <Field label="用例名称" required labelWidth={72} className="mb-0 flex-1">
                  <Input
                    value={editing.title}
                    maxLength={200}
                    onChange={(e) => setEditing((d) => ({ ...d, title: e.target.value }))}
                    placeholder="一句话说明这条用例验证什么"
                  />
                </Field>
                <Field label="维护人" required labelWidth={56} className="mb-0 w-[150px]">
                  <Input
                    value={editing.maintainerName}
                    maxLength={64}
                    onChange={(e) => setEditing((d) => ({ ...d, maintainerName: e.target.value }))}
                    placeholder="维护人"
                  />
                </Field>
              </div>
              <div className="mb-4 flex gap-3">
                <Field label="优先级" required labelWidth={72} className="mb-0 w-[150px]">
                  <Select
                    value={editing.priority}
                    onChange={(v) => setEditing((d) => ({ ...d, priority: v }))}
                    options={PRIORITY_OPTIONS}
                    clearable={false}
                  />
                </Field>
                <Field label="用例类型" required labelWidth={72} className="mb-0 w-[150px]">
                  <Select
                    value={editing.caseType}
                    onChange={(v) => setEditing((d) => ({ ...d, caseType: v }))}
                    options={CASE_TYPE_OPTIONS}
                    clearable={false}
                  />
                </Field>
              </div>
              <Field label="前置条件" labelWidth={72}>
                <Textarea
                  rows={2}
                  value={editing.precondition}
                  maxLength={1000}
                  onChange={(e) => setEditing((d) => ({ ...d, precondition: e.target.value }))}
                  placeholder="执行前需要准备的数据、账号或环境"
                />
              </Field>

              <div className="mb-4">
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-sm font-medium text-ink-2">操作步骤</span>
                  <Button
                    size="sm"
                    variant="text"
                    icon={Plus}
                    onClick={() => setEditing((d) => ({ ...d, steps: [...d.steps, { action: '', expected: '' }] }))}
                  >
                    新建操作步骤
                  </Button>
                </div>
                <div className="rounded-[8px] border border-line-1">
                  <div className="flex items-center gap-2 border-b border-line-3 bg-surface-subtle px-2 py-1.5 text-xs text-ink-3">
                    <span className="w-6 text-center">#</span>
                    <span className="flex-1">步骤描述</span>
                    <span className="flex-1">预期结果</span>
                    <span className="w-[76px] text-center">调整</span>
                  </div>
                  {editing.steps.map((step, i) => (
                    <div
                      key={i}
                      className="flex items-center gap-2 border-b border-line-3 px-2 py-1.5 last:border-b-0"
                      draggable
                      onDragStart={(e) => e.dataTransfer.setData('text/plain', String(i))}
                      onDragOver={(e) => e.preventDefault()}
                      onDrop={(e) => {
                        e.preventDefault()
                        const from = Number(e.dataTransfer.getData('text/plain'))
                        if (!Number.isNaN(from)) moveStepTo(from, i)
                      }}
                    >
                      <span className="w-6 cursor-grab text-center text-xs tabular-nums text-ink-4" title="拖拽排序">⋮⋮</span>
                      <Input
                        value={step.action}
                        maxLength={1000}
                        onChange={(e) => updateStep(i, { action: e.target.value })}
                        placeholder="在这一步做什么"
                        className="h-8 flex-1 text-xs"
                      />
                      <Input
                        value={step.expected}
                        maxLength={1000}
                        onChange={(e) => updateStep(i, { expected: e.target.value })}
                        placeholder="应该看到什么结果"
                        className="h-8 flex-1 text-xs"
                      />
                      <div className="flex w-[76px] items-center justify-center gap-0.5">
                        <IconButton icon={ArrowUp} size={22} tip="上移" onClick={() => moveStepTo(i, i - 1)} />
                        <IconButton icon={ArrowDown} size={22} tip="下移" onClick={() => moveStepTo(i, i + 1)} />
                        <IconButton
                          icon={Trash2}
                          size={22}
                          tip="删除步骤"
                          onClick={() =>
                            setEditing((d) => ({
                              ...d,
                              steps: d.steps.length > 1 ? d.steps.filter((_, idx) => idx !== i) : STEP_EMPTY(),
                            }))
                          }
                        />
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              <div className="mb-1.5 text-sm font-medium text-ink-2">备注</div>
              <RichTextEditor
                key={editing.id || 'new'}
                value={editing.remark}
                onChange={(html) => setEditing((d) => ({ ...d, remark: html }))}
                placeholder="补充说明、测试数据或注意事项"
              />

              {customProperties.length > 0 && (
                <div className="mt-4">
                  <p className="mb-2 text-sm font-medium text-ink-2">自定义属性</p>
                  <div className="grid grid-cols-2 gap-x-4">
                    {customProperties.map((p) => (
                      <PropertyField
                        key={p.id}
                        property={p}
                        value={editing.propertyValues?.[p.id] || ''}
                        onChange={(v) =>
                          setEditing((d) => ({ ...d, propertyValues: { ...(d.propertyValues || {}), [p.id]: v } }))
                        }
                      />
                    ))}
                  </div>
                </div>
              )}
            </div>

            <div className="w-[260px] shrink-0 border-l border-line-3 pl-4">
              <p className="mb-3 text-[13px] font-medium text-ink-1">属性</p>
              <Field label="所属用例库" required labelWidth={68}>
                <Select
                  value={editing.libraryId || libId}
                  onChange={(v) => setEditing((d) => ({ ...d, libraryId: v || libId, moduleId: null }))}
                  options={libraries.map((l) => ({ label: l.name, value: l.id }))}
                  disabled={!!editing.id}
                  clearable={false}
                />
              </Field>
              <Field label="所属模块" labelWidth={68}>
                <Select
                  value={editing.moduleId}
                  onChange={(v) => setEditing((d) => ({ ...d, moduleId: v || null }))}
                  options={moduleOptions}
                  placeholder="未分类"
                />
              </Field>

              <div className="mb-3">
                <div className="mb-1.5 flex items-center justify-between">
                  <span className="text-[13px] font-medium text-ink-2">关联工作项（{nonBugItems.length}）</span>
                  <button
                    type="button"
                    className="text-xs text-brand-500 hover:text-brand-600"
                    onClick={() => setPicker({ mode: 'all', fixedType: '' })}
                  >
                    + 选择
                  </button>
                </div>
                {nonBugItems.length === 0 ? (
                  <p className="text-xs text-ink-4">暂未关联</p>
                ) : (
                  <div className="space-y-1">
                    {nonBugItems.map((w) => (
                      <div key={w.workItemId} className="flex items-center gap-1 rounded-[6px] bg-surface-subtle px-2 py-1 text-xs">
                        <span className="shrink-0 tabular-nums text-ink-3">{w.identifier}</span>
                        <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
                        <button
                          type="button"
                          className="text-ink-4 hover:text-danger"
                          onClick={() =>
                            setEditing((d) => ({
                              ...d,
                              workItems: d.workItems.filter((x) => x.workItemId !== w.workItemId),
                            }))
                          }
                        >
                          ×
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div className="mb-3">
                <div className="mb-1.5 flex items-center justify-between">
                  <span className="text-[13px] font-medium text-ink-2">关联缺陷（{bugItems.length}）</span>
                  <button
                    type="button"
                    className="text-xs text-brand-500 hover:text-brand-600"
                    onClick={() => setPicker({ mode: 'bug', fixedType: 'BUG' })}
                  >
                    + 选择
                  </button>
                </div>
                {bugItems.length === 0 ? (
                  <p className="text-xs text-ink-4">暂未关联</p>
                ) : (
                  <div className="space-y-1">
                    {bugItems.map((w) => (
                      <div key={w.workItemId} className="flex items-center gap-1 rounded-[6px] bg-surface-subtle px-2 py-1 text-xs">
                        <span className="shrink-0 tabular-nums text-ink-3">{w.identifier}</span>
                        <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
                        <button
                          type="button"
                          className="text-ink-4 hover:text-danger"
                          onClick={() =>
                            setEditing((d) => ({
                              ...d,
                              workItems: d.workItems.filter((x) => x.workItemId !== w.workItemId),
                            }))
                          }
                        >
                          ×
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {editing.id && (
                <p className="text-2xs leading-5 text-ink-4">
                  修改用例不会影响已加入测试计划的步骤与统计快照；如需同步请重新添加用例。
                </p>
              )}
            </div>
          </div>
        )}
      </Modal>

      {picker && editing && (
        <WorkItemPickerModal
          open
          title={picker.mode === 'bug' ? '选择缺陷' : '选择工作项'}
          projectId={editing.projectId || ''}
          fixedType={picker.fixedType}
          selected={picker.mode === 'bug' ? bugItems : workItemsOfEditing}
          onClose={() => setPicker(null)}
          onConfirm={(list) => {
            if (picker.mode === 'bug') {
              setEditing((d) => ({ ...d, workItems: [...(d.workItems || []).filter((w) => w.workItemType !== 'BUG'), ...list] }))
            } else {
              setEditing((d) => ({ ...d, workItems: list }))
            }
          }}
        />
      )}

      {/* 模块弹窗 */}
      <Modal
        open={!!moduleModal}
        onClose={() => setModuleModal(null)}
        title={moduleModal?.id ? '编辑模块' : moduleModal?.parentId ? '新建子模块' : '新建一级模块'}
        width={440}
        footer={
          <>
            <Button variant="default" onClick={() => setModuleModal(null)}>
              取消
            </Button>
            <Button loading={savingModule} onClick={saveModule}>
              保存
            </Button>
          </>
        }
      >
        {moduleModal && (
          <>
            <Field label="模块名称" required>
              <Input
                value={moduleModal.name}
                maxLength={100}
                onChange={(e) => setModuleModal((m) => ({ ...m, name: e.target.value }))}
                placeholder="例如：登录与权限"
                autoFocus
              />
            </Field>
            <Field label="上级模块">
              <Select
                value={moduleModal.parentId || ''}
                onChange={(v) => setModuleModal((m) => ({ ...m, parentId: v || null }))}
                options={moduleOptions.filter((o) => o.value !== moduleModal.id)}
                placeholder="无（一级模块）"
              />
            </Field>
          </>
        )}
      </Modal>

      <ConfirmModal
        open={!!deletingModule}
        onClose={() => setDeletingModule(null)}
        onConfirm={removeModule}
        title="删除模块"
        content={`确定删除模块「${deletingModule?.name || ''}」吗？模块下还有子模块或未删除的用例时不能删除。`}
        danger
        confirmText="删除"
      />

      <ConfirmModal
        open={!!deletingCase}
        onClose={() => setDeletingCase(null)}
        onConfirm={removeCase}
        title="删除用例"
        content={`确定删除「${deletingCase?.title || ''}」吗？用例会移入回收站，可在用例库设置的回收站中还原。`}
        danger
        confirmText="删除"
      />

      <ConfirmModal
        open={confirmBatchDelete}
        onClose={() => setConfirmBatchDelete(false)}
        onConfirm={async () => {
          setConfirmBatchDelete(false)
          try {
            const r = await testCaseBatchApi({ action: 'DELETE', ids: selectedKeys })
            toast.success(`删除完成：成功 ${r?.success || 0} 条`)
            setSelectedKeys([])
            reloadAfterChange()
          } catch {
            /* 请求层已提示 */
          }
        }}
        title="批量删除用例"
        content={`确定删除选中的 ${selectedKeys.length} 条用例吗？删除后可在回收站还原。`}
        danger
        confirmText="删除"
      />

      {/* 批量弹窗 */}
      <Modal
        open={!!batchModal}
        onClose={() => setBatchModal(null)}
        title={batchModal === 'move' ? '移动用例' : batchModal === 'copy' ? '复制用例' : '关联测试计划'}
        width={480}
        footer={
          <>
            <Button variant="default" onClick={() => setBatchModal(null)}>
              取消
            </Button>
            <Button loading={batchRunning} onClick={submitBatch}>
              确定
            </Button>
          </>
        }
      >
        {batchModal === 'move' && (
          <Field label="目标模块" required labelWidth={84}>
            <Select
              value={batchTarget}
              onChange={setBatchTarget}
              options={moduleOptions}
              placeholder="选择目标模块"
              clearable={false}
            />
          </Field>
        )}
        {batchModal === 'copy' && (
          <>
            <Field label="目标用例库" required labelWidth={84}>
              <Select
                value={batchTargetLib}
                onChange={(v) => {
                  setBatchTargetLib(v || libId)
                  setBatchTarget('')
                }}
                options={libraries.map((l) => ({ label: l.name, value: l.id }))}
                clearable={false}
              />
            </Field>
            <Field label="目标模块" required labelWidth={84}>
              <Select
                value={batchTarget}
                onChange={setBatchTarget}
                options={[
                  { label: '未分类', value: '__none__' },
                  ...flattenModules(batchCopyModules).map((m) => ({
                    label: `${'　'.repeat(m.depth)}${m.name}`,
                    value: m.id,
                  })),
                ]}
                placeholder="选择目标模块"
                clearable={false}
              />
            </Field>
            <p className="pl-[96px] text-2xs leading-5 text-ink-4">已选 {selectedKeys.length} 条用例将复制到目标用例库，用例编号在目标库内重新生成。</p>
          </>
        )}
        {batchModal === 'linkPlan' && (
          <>
            <Field label="所属项目" required labelWidth={84}>
              <Select
                value={batchProjectId}
                onChange={(v) => loadBatchPlans(v || '')}
                options={batchProjects.map((p) => ({ label: p.projectName, value: String(p.projectId) }))}
                placeholder="选择项目"
                clearable={false}
              />
            </Field>
            <Field label="测试计划" required labelWidth={84}>
              <Select
                value={batchTarget}
                onChange={setBatchTarget}
                options={batchPlans.map((p) => ({ label: p.name, value: p.id }))}
                placeholder={batchPlans.length ? '选择测试计划' : '该项目下暂无测试计划'}
                clearable={false}
              />
            </Field>
            <p className="pl-[96px] text-2xs leading-5 text-ink-4">已选 {selectedKeys.length} 条用例；已存在于计划中的用例会自动跳过。</p>
          </>
        )}
      </Modal>
    </Page>
  )
}

function workItemsOfEditingOf(c) {
  return c?.workItems || []
}

function WorkItemRow({ w }) {
  return (
    <div className="flex items-center gap-2 rounded-[6px] border border-line-3 px-2 py-1.5 text-xs">
      <span className="shrink-0 tabular-nums text-ink-3">{w.identifier || '—'}</span>
      <span className="min-w-0 flex-1 truncate text-ink-1">{w.taskName}</span>
      <Tag tone={w.workItemType === 'BUG' ? 'danger' : w.workItemType === 'REQUIREMENT' ? 'primary' : 'info'}>
        {w.workItemTypeName || w.workItemType}
      </Tag>
      <span className="shrink-0 text-ink-3">{workItemStatusName(w.status)}</span>
      <span className="shrink-0 text-ink-4">{w.priorityName || workItemPriorityName(w.taskPriority)}</span>
    </div>
  )
}

/** 自定义属性输入控件：按属性类型渲染 */
function PropertyField({ property, value, onChange }) {
  const options = (property.options || []).map((o) => ({
    label: o.label ?? o.value ?? String(o),
    value: String(o.value ?? o.label ?? o),
  }))
  const required = property.required === 1
  return (
    <Field label={property.name} required={required} labelWidth={88} vertical>
      {property.propType === 'SELECT' ? (
        <Select value={value} onChange={(v) => onChange?.(v || '')} options={options} placeholder="请选择" />
      ) : property.propType === 'MULTI_SELECT' ? (
        <div className="flex flex-wrap gap-1.5">
          {options.map((o) => {
            const chosen = String(value || '').split(',').filter(Boolean).includes(o.value)
            return (
              <button
                key={o.value}
                type="button"
                onClick={() => {
                  const cur = String(value || '').split(',').filter(Boolean)
                  const next = chosen ? cur.filter((x) => x !== o.value) : [...cur, o.value]
                  onChange?.(next.join(','))
                }}
              >
                <Tag tone={chosen ? 'primary' : 'default'}>{o.label}</Tag>
              </button>
            )
          })}
        </div>
      ) : property.propType === 'LONGTEXT' || property.propType === 'RICHTEXT' ? (
        <Textarea rows={2} value={value} onChange={(e) => onChange?.(e.target.value)} placeholder="请输入" />
      ) : (
        <Input
          type={property.propType === 'NUMBER' ? 'number' : property.propType === 'DATETIME' ? 'datetime-local' : 'text'}
          value={value}
          onChange={(e) => onChange?.(e.target.value)}
          placeholder="请输入"
        />
      )}
    </Field>
  )
}