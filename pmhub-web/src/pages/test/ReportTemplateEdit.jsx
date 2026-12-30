import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ArrowDown, ArrowLeft, ArrowUp, ChevronDown, ChevronRight, GripVertical, Trash2 } from 'lucide-react'
import { Button, ConfirmModal, Input, Tag, toast } from '@/ui'
import { testTemplateDetailApi, testTemplateSaveApi } from '@/api/test'
import { RichTextEditor } from './components'
import { COMPONENT_TYPE, SYSTEM_COMPONENTS } from './shared.jsx'

const COMPONENT_DESC = {
  OVERVIEW: '测试报告的基础信息（测试人员、起止时间、关联计划执行统计）与总结',
  CASE_RESULT_DIST: '各关联测试计划用例执行结果（通过/失败/阻塞/跳过）数量与占比',
  CASE_MODULE_DIST: '关联计划中用例所属功能模块的分布',
  DEFECT_PRIORITY_DIST: '关联缺陷按优先级分布统计',
  DEFECT_LIST: '关联缺陷明细列表：编号、名称、优先级、状态、所属计划',
  RICH_TEXT: '自定义富文本内容，可添加多段',
}

/** 测试报告模板编辑：左侧组件库 + 右侧画布 */
export default function ReportTemplateEdit() {
  const { id } = useParams()
  const isNew = !id || id === 'new'
  const navigate = useNavigate()

  const [name, setName] = useState('')
  const [components, setComponents] = useState([])
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [cancelOpen, setCancelOpen] = useState(false)
  const [dirty, setDirty] = useState(false)
  const [collapsed, setCollapsed] = useState({})
  const [dragIndex, setDragIndex] = useState(null)
  const [dragOverIndex, setDragOverIndex] = useState(null)
  const uidSeed = Date.now()

  const load = useCallback(() => {
    if (isNew) {
      setName('')
      setComponents([])
      setDirty(false)
      return
    }
    setLoading(true)
    testTemplateDetailApi(id)
      .then((r) => {
        const t = r || {}
        setName(t.name || '')
        setComponents(
          (t.components || []).map((c, i) => ({
            _uid: `${c.type}-${i}-${Date.now()}`,
            type: c.type,
            title: c.title || COMPONENT_TYPE[c.type] || '',
            content: c.content || '',
          })),
        )
        setCollapsed({})
        setDirty(false)
      })
      .catch(() => {
        setName('')
        setComponents([])
      })
      .finally(() => setLoading(false))
  }, [id, isNew])

  useEffect(() => {
    load()
  }, [load])

  const hasType = (type) => components.some((c) => c.type === type)

  const addComponent = (type) => {
    if (type !== 'RICH_TEXT' && hasType(type)) return toast.warning('该组件已添加')
    setComponents((list) => [
      ...list,
      {
        _uid: `new-${type}-${uidSeed}-${list.length}`,
        type,
        title: type === 'RICH_TEXT' ? '自定义内容' : COMPONENT_TYPE[type] || '',
        content: '',
      },
    ])
    setDirty(true)
  }

  const toggleCollapse = (uid) => {
    setCollapsed((m) => ({ ...m, [uid]: !m[uid] }))
  }

  const collapseAll = (flag) => {
    if (!flag) {
      setCollapsed({})
      return
    }
    const next = {}
    components.forEach((c) => {
      next[c._uid] = true
    })
    setCollapsed(next)
  }

  const reorderComponents = (from, to) => {
    if (from === null || Number.isNaN(from) || from < 0 || from >= components.length) return
    if (to < 0 || to >= components.length || from === to) return
    setComponents((list) => {
      const next = [...list]
      const [moved] = next.splice(from, 1)
      next.splice(to, 0, moved)
      return next
    })
    setDirty(true)
  }

  const dragProps = (index) => ({
    onDragOver: (e) => {
      if (dragIndex === null) return
      e.preventDefault()
      e.dataTransfer.dropEffect = 'move'
      if (dragOverIndex !== index) setDragOverIndex(index)
    },
    onDrop: (e) => {
      e.preventDefault()
      const raw = e.dataTransfer.getData('text/plain')
      const from = dragIndex !== null ? dragIndex : raw === '' ? null : Number(raw)
      reorderComponents(from, index)
      setDragIndex(null)
      setDragOverIndex(null)
    },
  })

  const updateComponent = (index, patch) => {
    setComponents((list) => list.map((c, i) => (i === index ? { ...c, ...patch } : c)))
    setDirty(true)
  }

  const moveComponent = (index, delta) => {
    const target = index + delta
    if (target < 0 || target >= components.length) return
    setComponents((list) => {
      const next = [...list]
      ;[next[index], next[target]] = [next[target], next[index]]
      return next
    })
    setDirty(true)
  }

  const removeComponent = (index) => {
    setComponents((list) => list.filter((_, i) => i !== index))
    setDirty(true)
  }

  const save = async () => {
    const n = name.trim()
    if (!n) return toast.warning('请填写模板名称')
    if (components.length === 0) return toast.warning('请至少添加一个组件')
    const emptyTitle = components.findIndex((c) => !String(c.title || '').trim())
    if (emptyTitle >= 0) return toast.warning(`第 ${emptyTitle + 1} 个组件缺少标题`)
    setSaving(true)
    try {
      const newId = await testTemplateSaveApi({
        id: isNew ? undefined : id,
        name: n,
        components: components.map((c) => ({ type: c.type, title: c.title.trim(), content: c.content || '' })),
      })
      toast.success('报告模板已保存')
      setDirty(false)
      if (isNew && newId) navigate(`/test/reports/templates/${newId}/edit`, { replace: true })
      else navigate('/test/reports/templates')
    } catch {
      /* 请求层已提示 */
    } finally {
      setSaving(false)
    }
  }

  const goBack = () => {
    if (dirty) setCancelOpen(true)
    else navigate('/test/reports/templates')
  }

  return (
    <div className="mx-auto w-full max-w-[1440px] px-6 py-5">
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <button
          type="button"
          className="flex h-8 w-8 items-center justify-center rounded-[8px] text-ink-3 hover:bg-surface-hover hover:text-ink-1"
          title="返回模板列表"
          onClick={goBack}
        >
          <ArrowLeft size={17} />
        </button>
        <span className="text-[13px] text-ink-3">报告模板</span>
        <span className="text-ink-5">/</span>
        <Input
          value={name}
          maxLength={120}
          onChange={(e) => {
            setName(e.target.value)
            setDirty(true)
          }}
          placeholder="请输入模板名称"
          className="h-9 w-[320px] text-[15px] font-semibold"
        />
        {isNew && <Tag tone="info">新建模板</Tag>}
        <div className="ml-auto flex items-center gap-2">
          <Button variant="default" onClick={goBack}>
            取消
          </Button>
          <Button loading={saving} disabled={loading} onClick={save}>
            保存
          </Button>
        </div>
      </div>

      <div className="flex items-start gap-4">
        {/* 左侧组件库 */}
        <aside className="w-[264px] shrink-0 rounded-[6px] border border-line-1 bg-surface-card p-4">
          <p className="text-[13px] font-semibold text-ink-1">组件库</p>
          <p className="mb-3 mt-1 text-xs text-ink-4">点击组件添加到右侧画布，报告将按画布顺序展示</p>
          <div className="space-y-2">
            {SYSTEM_COMPONENTS.map((type) => {
              const added = hasType(type)
              return (
                <button
                  key={type}
                  type="button"
                  disabled={added}
                  onClick={() => addComponent(type)}
                  className={`w-full rounded-[8px] border px-3 py-2.5 text-left transition-colors ${
                    added ? 'cursor-not-allowed border-line-3 bg-surface-subtle opacity-60' : 'border-line-1 bg-surface-card hover:border-brand-300 hover:bg-brand-50/40'
                  }`}
                >
                  <span className="flex items-center justify-between text-[13px] font-medium text-ink-1">
                    {COMPONENT_TYPE[type]}
                    <span className={`text-xs ${added ? 'text-ink-4' : 'text-brand-500'}`}>{added ? '已添加' : '+ 添加'}</span>
                  </span>
                  <span className="mt-1 block text-2xs leading-4 text-ink-4">{COMPONENT_DESC[type]}</span>
                </button>
              )
            })}
          </div>
          <p className="mb-2 mt-4 text-xs font-medium text-ink-3">自定义组件</p>
          <button
            type="button"
            onClick={() => addComponent('RICH_TEXT')}
            className="w-full rounded-[8px] border border-dashed border-line-2 px-3 py-2.5 text-left transition-colors hover:border-brand-300 hover:bg-brand-50/40"
          >
            <span className="flex items-center justify-between text-[13px] font-medium text-ink-1">
              富文本模板
              <span className="text-xs text-brand-500">+ 添加</span>
            </span>
            <span className="mt-1 block text-2xs leading-4 text-ink-4">{COMPONENT_DESC.RICH_TEXT}</span>
          </button>
        </aside>

        {/* 右侧画布 */}
        <main className="min-w-0 flex-1">
          <div className="rounded-[6px] border border-line-1 bg-surface-card">
            <div className="flex items-center justify-between border-b border-line-3 px-5 py-3">
              <span className="text-[13px] font-semibold text-ink-1">报告内容</span>
              <div className="flex items-center gap-3">
                <span className="text-xs text-ink-4">共 {components.length} 个组件 · 拖拽左侧手柄调整顺序</span>
                {components.length > 0 && (
                  <button
                    type="button"
                    className="text-xs text-brand-500 hover:text-brand-600"
                    onClick={() => collapseAll(!Object.values(collapsed).some(Boolean))}
                  >
                    {Object.values(collapsed).some(Boolean) ? '全部展开' : '全部折叠'}
                  </button>
                )}
              </div>
            </div>
            <div className="space-y-3 p-5">
              {loading && <div className="py-10 text-center text-xs text-ink-4">加载中…</div>}
              {!loading && components.length === 0 && (
                <div className="flex flex-col items-center justify-center rounded-[8px] border border-dashed border-line-2 py-14 text-center">
                  <p className="text-[13px] text-ink-3">画布还是空的</p>
                  <p className="mt-1 text-xs text-ink-4">从左侧组件库点击组件，添加到报告模板中</p>
                </div>
              )}
              {!loading &&
                components.map((c, i) => {
                  const isCollapsed = !!collapsed[c._uid]
                  const isDragging = dragIndex === i
                  const isDragOver = dragIndex !== null && dragOverIndex === i && dragIndex !== i
                  return (
                    <div
                      key={c._uid}
                      {...dragProps(i)}
                      className={`rounded-[6px] border bg-surface-card transition-shadow ${
                        isDragOver ? 'border-brand-400 shadow-[0_0_0_3px_rgba(99,102,241,0.12)]' : 'border-line-1'
                      } ${isDragging ? 'opacity-50' : ''}`}
                    >
                      <div className={`flex items-center gap-2 px-4 py-2.5 ${isCollapsed ? '' : 'border-b border-line-3'}`}>
                        <span
                          draggable
                          title="拖拽调整顺序"
                          className="flex h-7 w-5 shrink-0 cursor-grab items-center justify-center rounded text-ink-4 hover:bg-surface-hover hover:text-ink-2 active:cursor-grabbing"
                          onDragStart={(e) => {
                            setDragIndex(i)
                            e.dataTransfer.effectAllowed = 'move'
                            e.dataTransfer.setData('text/plain', String(i))
                          }}
                          onDragEnd={() => {
                            setDragIndex(null)
                            setDragOverIndex(null)
                          }}
                        >
                          <GripVertical size={15} />
                        </span>
                        <button
                          type="button"
                          title={isCollapsed ? '展开组件' : '折叠组件'}
                          className="flex h-7 w-6 shrink-0 items-center justify-center rounded text-ink-3 hover:bg-surface-hover hover:text-ink-1"
                          onClick={() => toggleCollapse(c._uid)}
                        >
                          {isCollapsed ? <ChevronRight size={15} /> : <ChevronDown size={15} />}
                        </button>
                        <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-[5px] bg-surface-subtle text-xs tabular-nums text-ink-3">{i + 1}</span>
                        <Tag tone={c.type === 'RICH_TEXT' ? 'purple' : 'info'}>{COMPONENT_TYPE[c.type] || c.type}</Tag>
                        <Input
                          value={c.title}
                          maxLength={120}
                          onChange={(e) => updateComponent(i, { title: e.target.value })}
                          placeholder="组件标题"
                          className="h-8 max-w-[280px] text-[13px] font-medium"
                        />
                        <div className="ml-auto flex items-center gap-1">
                          <Button size="xs" variant="ghost" icon={ArrowUp} disabled={i === 0} onClick={() => moveComponent(i, -1)}>
                            上移
                          </Button>
                          <Button size="xs" variant="ghost" icon={ArrowDown} disabled={i === components.length - 1} onClick={() => moveComponent(i, 1)}>
                            下移
                          </Button>
                          <Button size="xs" variant="ghost" icon={Trash2} onClick={() => removeComponent(i)}>
                            移除
                          </Button>
                        </div>
                      </div>
                      {!isCollapsed && (
                        <div className="p-4">
                          {c.type === 'RICH_TEXT' ? (
                            <>
                              <RichTextEditor
                                value={c.content}
                                onChange={(v) => updateComponent(i, { content: v })}
                                placeholder="填写该富文本组件的默认内容（可选）"
                                minHeight={100}
                              />
                              <p className="mt-2 text-2xs leading-4 text-ink-4">
                                提示：当组件标题为「总结」时，报告详情展示该报告自己的总结内容，在报告详情中即可编辑；其他标题展示此处维护的固定内容。
                              </p>
                            </>
                          ) : (
                            <div className="rounded-[8px] border border-dashed border-line-2 bg-surface-subtle/60 px-4 py-5 text-xs leading-5 text-ink-4">
                              {COMPONENT_DESC[c.type]}
                              {c.type === 'OVERVIEW' && '；报告详情中展示实时数据，并可在其中编辑总结'}
                            </div>
                          )}
                        </div>
                      )}
                    </div>
                  )
                })}
            </div>
          </div>
        </main>
      </div>

      <ConfirmModal
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        onConfirm={() => navigate('/test/reports/templates')}
        title="放弃修改"
        content="当前模板有未保存的修改，确定离开吗？"
        confirmText="离开"
      />
    </div>
  )
}