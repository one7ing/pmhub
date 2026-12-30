import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Plus, Trash2 } from 'lucide-react'
import {
  Button,
  Checkbox,
  ConfirmModal,
  DataTable,
  Field,
  IconButton,
  Input,
  Modal,
  Page,
  Pagination,
  SearchInput,
  Select,
  Switch,
  Tabs,
  Tag,
  toast,
} from '@/ui'
import {
  testCaseRecycleClearApi,
  testCaseRecyclePageApi,
  testCaseRecyclePurgeApi,
  testCaseRecycleRestoreApi,
  testLibraryDeleteApi,
  testLibraryDetailApi,
  testLibraryPermissionListApi,
  testLibraryPermissionSaveApi,
  testLibrarySaveApi,
  testPropertyConfigCopyApi,
  testPropertyConfigDeleteApi,
  testPropertyConfigListApi,
  testPropertyConfigSaveApi,
  testPropertyDeleteApi,
  testPropertyListApi,
  testPropertySaveApi,
} from '@/api/test'
import { SubjectEditor } from './components'
import { LIBRARY_PERM_DESC, PROP_TYPE, PROP_TYPE_OPTIONS, fmtTime } from './shared.jsx'

const TABS = [
  { key: 'info', label: '用例库信息' },
  { key: 'properties', label: '用例属性' },
  { key: 'configs', label: '属性配置' },
  { key: 'permission', label: '权限配置' },
  { key: 'recycle', label: '回收站' },
  { key: 'danger', label: '删除用例库' },
]

const EMPTY_PROPERTY = { id: '', name: '', propType: 'TEXT', options: [], required: false, enabled: true, sortNo: 0 }

/** 用例库设置：信息 / 用例属性 / 属性配置 / 权限 / 回收站 / 删除 */
export default function CaseSettings() {
  const { libId, tab = 'info' } = useParams()
  const navigate = useNavigate()
  const activeTab = TABS.some((t) => t.key === tab) ? tab : 'info'

  const [detail, setDetail] = useState(null)
  const [configs, setConfigs] = useState([])
  const [properties, setProperties] = useState([])
  const [savingInfo, setSavingInfo] = useState(false)
  const [infoForm, setInfoForm] = useState({ name: '', propertyConfigId: 'cfg_default' })

  const [propertyModal, setPropertyModal] = useState(null)
  const [savingProperty, setSavingProperty] = useState(false)
  const [deletingProperty, setDeletingProperty] = useState(null)

  const [configModal, setConfigModal] = useState(null)
  const [savingConfig, setSavingConfig] = useState(false)
  const [deletingConfig, setDeletingConfig] = useState(null)

  const [permGroups, setPermGroups] = useState([])
  const [savingPerm, setSavingPerm] = useState(false)

  const [recycle, setRecycle] = useState({ list: [], total: 0 })
  const [recyclePage, setRecyclePage] = useState(1)
  const [recycleSize, setRecycleSize] = useState(10)
  const [recycleKeyword, setRecycleKeyword] = useState('')
  const [recycleApplied, setRecycleApplied] = useState('')
  const [recycleLoading, setRecycleLoading] = useState(false)
  const [recycleSelected, setRecycleSelected] = useState([])
  const [confirmRecycle, setConfirmRecycle] = useState(null)

  const [deleteLibOpen, setDeleteLibOpen] = useState(false)
  const [deletingLib, setDeletingLib] = useState(false)

  const loadDetail = useCallback(() => {
    if (!libId) return
    testLibraryDetailApi(libId)
      .then((r) => {
        setDetail(r || null)
        setInfoForm({
          name: r?.library?.name || '',
          propertyConfigId: r?.library?.propertyConfigId || 'cfg_default',
        })
      })
      .catch(() => setDetail(null))
  }, [libId])

  const loadConfigs = useCallback(() => {
    testPropertyConfigListApi()
      .then((r) => setConfigs(Array.isArray(r) ? r : []))
      .catch(() => setConfigs([]))
  }, [])

  const loadProperties = useCallback(() => {
    testPropertyListApi()
      .then((r) => setProperties(Array.isArray(r) ? r : []))
      .catch(() => setProperties([]))
  }, [])

  const loadPermissions = useCallback(() => {
    if (!libId) return
    testLibraryPermissionListApi(libId)
      .then((r) => setPermGroups(Array.isArray(r) ? r : []))
      .catch(() => setPermGroups([]))
  }, [libId])

  const loadRecycle = useCallback(() => {
    if (!libId) return
    setRecycleLoading(true)
    testCaseRecyclePageApi({
      pageNum: recyclePage,
      pageSize: recycleSize,
      libraryId: libId,
      keyword: recycleApplied || undefined,
    })
      .then((r) => setRecycle({ list: r?.list || [], total: Number(r?.total || 0) }))
      .catch(() => setRecycle({ list: [], total: 0 }))
      .finally(() => setRecycleLoading(false))
  }, [libId, recyclePage, recycleSize, recycleApplied])

  useEffect(() => {
    loadDetail()
    loadConfigs()
    loadProperties()
  }, [loadDetail, loadConfigs, loadProperties])

  useEffect(() => {
    if (activeTab === 'permission') loadPermissions()
    if (activeTab === 'recycle') loadRecycle()
  }, [activeTab, loadPermissions, loadRecycle])

  const allPropertyIds = useMemo(() => properties.map((p) => p.id), [properties])
  const systemPropertyIds = useMemo(() => properties.filter((p) => p.systemFlag === 1).map((p) => p.id), [properties])

  const saveInfo = async () => {
    if (!infoForm.name.trim()) return toast.warning('请填写用例库名称')
    setSavingInfo(true)
    try {
      await testLibrarySaveApi({ id: libId, name: infoForm.name.trim(), propertyConfigId: infoForm.propertyConfigId })
      toast.success('用例库信息已更新')
      loadDetail()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingInfo(false)
    }
  }

  // ---------------------------- 用例属性 ----------------------------
  const openProperty = (p) => {
    if (p) {
      setPropertyModal({
        id: p.id,
        name: p.name || '',
        propType: p.propType || 'TEXT',
        options: (p.options || []).map((o) => ({ value: String(o.value ?? ''), label: String(o.label ?? '') })),
        required: p.required === 1,
        enabled: p.enabled !== 0,
        sortNo: p.sortNo || 0,
        systemFlag: p.systemFlag,
      })
    } else {
      setPropertyModal({ ...EMPTY_PROPERTY, options: [] })
    }
  }

  const saveProperty = async () => {
    if (!propertyModal.name.trim()) return toast.warning('请填写属性名称')
    const needOptions = propertyModal.propType === 'SELECT' || propertyModal.propType === 'MULTI_SELECT'
    const options = (propertyModal.options || []).filter((o) => (o.label || '').trim() || (o.value || '').trim())
    if (needOptions && options.length === 0) return toast.warning('单选 / 多选菜单至少需要一个选项')
    setSavingProperty(true)
    try {
      await testPropertySaveApi({
        id: propertyModal.id || undefined,
        name: propertyModal.name.trim(),
        propType: propertyModal.propType,
        options: needOptions ? options.map((o) => ({ value: (o.value || o.label).trim(), label: (o.label || o.value).trim() })) : [],
        required: propertyModal.required ? 1 : 0,
        enabled: propertyModal.enabled ? 1 : 0,
        sortNo: Number(propertyModal.sortNo) || 0,
      })
      toast.success(propertyModal.id ? '属性已更新' : '属性已创建')
      setPropertyModal(null)
      loadProperties()
      loadConfigs()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingProperty(false)
    }
  }

  const removeProperty = async () => {
    if (!deletingProperty) return
    try {
      await testPropertyDeleteApi(deletingProperty.id)
      toast.success('属性已删除')
      setDeletingProperty(null)
      loadProperties()
      loadConfigs()
    } catch {
      /* 请求层已提示 */
    }
  }

  // ---------------------------- 属性配置 ----------------------------
  const openConfig = (cfg) => {
    if (cfg) {
      const ids = cfg.propertyIds || []
      setConfigModal({
        id: cfg.id,
        name: cfg.name || '',
        propertyIds: ids.length ? ids : [...systemPropertyIds],
        systemFlag: cfg.systemFlag,
      })
    } else {
      setConfigModal({ id: '', name: '', propertyIds: [...systemPropertyIds], systemFlag: 0 })
    }
  }

  const toggleConfigProperty = (id, checked) => {
    if (systemPropertyIds.includes(id)) return
    setConfigModal((c) => ({
      ...c,
      propertyIds: checked ? [...new Set([...c.propertyIds, id])] : c.propertyIds.filter((x) => x !== id),
    }))
  }

  const saveConfig = async () => {
    if (!configModal.name.trim()) return toast.warning('请填写配置名称')
    setSavingConfig(true)
    try {
      // 系统属性固定包含，避免误删后用例表单缺字段
      const ids = [...new Set([...systemPropertyIds, ...configModal.propertyIds])].filter((id) => allPropertyIds.includes(id) || systemPropertyIds.includes(id))
      await testPropertyConfigSaveApi({ id: configModal.id || undefined, name: configModal.name.trim(), propertyIds: ids })
      toast.success(configModal.id ? '属性配置已更新' : '属性配置已创建')
      setConfigModal(null)
      loadConfigs()
      loadDetail()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingConfig(false)
    }
  }

  const copyConfig = async (cfg) => {
    try {
      await testPropertyConfigCopyApi(cfg.id)
      toast.success('已复制属性配置')
      loadConfigs()
    } catch {
      /* 请求层已提示 */
    }
  }

  const removeConfig = async () => {
    if (!deletingConfig) return
    try {
      await testPropertyConfigDeleteApi(deletingConfig.id)
      toast.success('属性配置已删除')
      setDeletingConfig(null)
      loadConfigs()
    } catch {
      /* 请求层已提示 */
    }
  }

  // ---------------------------- 权限配置 ----------------------------
  const updatePermGroup = (permCode, items) => {
    setPermGroups((groups) => groups.map((g) => (g.permCode === permCode ? { ...g, items } : g)))
  }

  const savePermissions = async () => {
    setSavingPerm(true)
    try {
      const items = permGroups.flatMap((g) =>
        (g.items || []).map((it) => ({
          permCode: g.permCode,
          subjectType: it.subjectType,
          subjectId: it.subjectId,
          subjectName: it.subjectName,
        }))
      )
      await testLibraryPermissionSaveApi({ libraryId: libId, items })
      toast.success('权限配置已保存')
      loadPermissions()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingPerm(false)
    }
  }

  // ---------------------------- 回收站 ----------------------------
  const doRestore = async (ids) => {
    if (!ids.length) return toast.warning('请先选择用例')
    try {
      await testCaseRecycleRestoreApi(ids)
      toast.success('用例已还原')
      setRecycleSelected([])
      loadRecycle()
    } catch {
      /* 请求层已提示 */
    }
  }

  const doPurge = async () => {
    if (!confirmRecycle) return
    try {
      if (confirmRecycle.type === 'purge') await testCaseRecyclePurgeApi(confirmRecycle.ids)
      if (confirmRecycle.type === 'clear') await testCaseRecycleClearApi(libId)
      toast.success(confirmRecycle.type === 'clear' ? '回收站已清空' : '用例已彻底删除')
      setConfirmRecycle(null)
      setRecycleSelected([])
      loadRecycle()
    } catch {
      /* 请求层已提示 */
    }
  }

  const deleteLibrary = async () => {
    setDeletingLib(true)
    try {
      await testLibraryDeleteApi(libId)
      toast.success('用例库已删除')
      setDeleteLibOpen(false)
      navigate('/test/cases')
    } catch {
      /* 请求层已提示 */
    } finally {
      setDeletingLib(false)
    }
  }

  const libraryName = detail?.library?.name || '用例库'

  return (
    <Page>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2">
          <button type="button" className="text-[13px] text-ink-3 hover:text-brand-500" onClick={() => navigate('/test/cases')}>
            测试管理 / 用例
          </button>
          <span className="text-ink-5">/</span>
          <span className="truncate text-[13px] font-medium text-ink-1">{libraryName}</span>
          <span className="text-ink-5">/</span>
          <span className="text-[13px] text-ink-3">用例库设置</span>
        </div>
        <Tabs
          bordered={false}
          value="setting"
          onChange={(k) => k === 'case' && navigate(`/test/cases/${libId}`)}
          items={[
            { key: 'case', label: '用例' },
            { key: 'setting', label: '用例库设置' },
          ]}
        />
      </div>

      <Tabs
        items={TABS}
        value={activeTab}
        onChange={(k) => navigate(`/test/cases/${libId}/settings/${k}`)}
      />

      {activeTab === 'info' && (
        <div className="max-w-[620px] rounded-[6px] border border-line-1 bg-surface-card p-6">
          <Field label="用例库名称" required labelWidth={110}>
            <Input
              value={infoForm.name}
              maxLength={120}
              onChange={(e) => setInfoForm((f) => ({ ...f, name: e.target.value }))}
              placeholder="用例库名称"
            />
          </Field>
          <Field label="用例属性配置" required labelWidth={110}>
            <Select
              value={infoForm.propertyConfigId}
              onChange={(v) => setInfoForm((f) => ({ ...f, propertyConfigId: v || 'cfg_default' }))}
              options={configs.map((c) => ({ label: c.name, value: c.id }))}
              placeholder="默认配置"
              clearable={false}
            />
          </Field>
          <div className="pl-[122px]">
            <Button loading={savingInfo} onClick={saveInfo}>
              更新信息
            </Button>
          </div>
        </div>
      )}

      {activeTab === 'properties' && (
        <div className="flex flex-col gap-3">
          <div className="flex items-center justify-between">
            <p className="text-[13px] text-ink-3">用例属性决定用例表单里展示的字段：系统属性可以修改选项与是否必填，自定义属性可新增和删除。</p>
            <Button size="sm" icon={Plus} onClick={() => openProperty(null)}>
              新建属性
            </Button>
          </div>
          <div className="pm-card overflow-hidden">
            <DataTable
              data={properties}
              rowKey="id"
              columns={[
                { key: 'name', title: '属性名称', ellipsis: true },
                { key: 'propKey', title: '属性标识', width: 130, render: (r) => <span className="text-xs text-ink-4">{r.propKey}</span> },
                { key: 'propType', title: '属性类型', width: 100, render: (r) => <span className="text-ink-3">{PROP_TYPE[r.propType] || r.propType}</span> },
                {
                  key: 'usedConfigNames',
                  title: '使用到的配置',
                  width: 200,
                  ellipsis: true,
                  render: (r) => <span className="text-ink-3">{(r.usedConfigNames || []).length ? r.usedConfigNames.join('、') : '—'}</span>,
                },
                { key: 'required', title: '是否必填', width: 84, render: (r) => (r.required === 1 ? <Tag tone="warning">必填</Tag> : <span className="text-ink-4">否</span>) },
                { key: 'enabled', title: '启用', width: 72, render: (r) => (r.enabled === 0 ? <Tag>停用</Tag> : <Tag tone="success">启用</Tag>) },
                {
                  key: 'op',
                  title: '操作',
                  width: 110,
                  align: 'center',
                  render: (r) => (
                    <div className="flex items-center justify-center gap-2">
                      <button type="button" className="text-xs text-brand-500 hover:text-brand-600" onClick={() => openProperty(r)}>
                        编辑
                      </button>
                      {r.systemFlag !== 1 && (
                        <button type="button" className="text-xs text-ink-4 hover:text-danger" onClick={() => setDeletingProperty(r)}>
                          删除
                        </button>
                      )}
                    </div>
                  ),
                },
              ]}
              emptyText="还没有用例属性"
            />
          </div>
        </div>
      )}

      {activeTab === 'configs' && (
        <div className="flex flex-col gap-3">
          <div className="flex items-center justify-between">
            <p className="text-[13px] text-ink-3">属性配置是一组用例属性的集合：用例库选择某个配置后，新建 / 编辑用例时按该配置展示属性。</p>
            <Button size="sm" icon={Plus} onClick={() => openConfig(null)}>
              新建属性配置
            </Button>
          </div>
          <div className="pm-card overflow-hidden">
            <DataTable
              data={configs}
              rowKey="id"
              columns={[
                {
                  key: 'name',
                  title: '配置名称',
                  ellipsis: true,
                  render: (r) => (
                    <span className="flex items-center gap-2">
                      <span className="text-ink-1">{r.name}</span>
                      {r.systemFlag === 1 && <Tag tone="info">内置</Tag>}
                    </span>
                  ),
                },
                {
                  key: 'usedLibraries',
                  title: '使用到的用例库',
                  ellipsis: true,
                  render: (r) => <span className="text-ink-3">{(r.usedLibraries || []).length ? r.usedLibraries.join('、') : '—'}</span>,
                },
                { key: 'propertyCount', title: '属性数量', width: 90, align: 'right', render: (r) => <span className="tabular-nums text-ink-2">{Number(r.propertyCount || 0)}</span> },
                { key: 'updatedTime', title: '更新时间', width: 150, render: (r) => <span className="text-xs tabular-nums text-ink-4">{fmtTime(r.updatedTime)}</span> },
                {
                  key: 'op',
                  title: '操作',
                  width: 150,
                  align: 'center',
                  render: (r) => (
                    <div className="flex items-center justify-center gap-2">
                      <button type="button" className="text-xs text-brand-500 hover:text-brand-600" onClick={() => openConfig(r)}>
                        编辑
                      </button>
                      <button type="button" className="text-xs text-brand-500 hover:text-brand-600" onClick={() => copyConfig(r)}>
                        复制
                      </button>
                      {r.systemFlag !== 1 && (
                        <button
                          type="button"
                          className="text-xs text-ink-4 hover:text-danger"
                          title={(r.usedLibraries || []).length ? '正被用例库使用，不能删除' : '删除'}
                          onClick={() => {
                            if ((r.usedLibraries || []).length) return toast.warning('该属性配置正被用例库使用，不能删除')
                            setDeletingConfig(r)
                          }}
                        >
                          删除
                        </button>
                      )}
                    </div>
                  ),
                },
              ]}
              emptyText="还没有属性配置"
            />
          </div>
        </div>
      )}

      {activeTab === 'permission' && (
        <div className="flex flex-col gap-3">
          <div className="flex items-center justify-between">
            <p className="text-[13px] text-ink-3">为角色或成员单独授予操作权限；用例库创建人与管理员始终拥有全部权限，所有登录用户默认可以查看。</p>
            <Button size="sm" loading={savingPerm} onClick={savePermissions}>
              保存权限
            </Button>
          </div>
          <div className="flex flex-col gap-3">
            {permGroups.map((g) => (
              <div key={g.permCode} className="rounded-[6px] border border-line-1 bg-surface-card p-4">
                <p className="text-[14px] font-semibold text-ink-1">{g.permName || g.permCode}</p>
                <p className="mb-3 mt-0.5 text-xs text-ink-4">{LIBRARY_PERM_DESC[g.permCode] || ''}</p>
                <SubjectEditor items={g.items || []} onChange={(items) => updatePermGroup(g.permCode, items)} />
              </div>
            ))}
          </div>
        </div>
      )}

      {activeTab === 'recycle' && (
        <div className="flex flex-col gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <Button size="sm" variant="default" disabled={!recycleSelected.length} onClick={() => doRestore(recycleSelected)}>
              放回原处
            </Button>
            <Button
              size="sm"
              variant="default"
              disabled={!recycleSelected.length}
              onClick={() => setConfirmRecycle({ type: 'purge', ids: recycleSelected })}
            >
              彻底删除
            </Button>
            <SearchInput
              value={recycleKeyword}
              onChange={setRecycleKeyword}
              placeholder="搜索编号、用例名称、所属模块、删除人，回车确认"
              className="w-[320px]"
              onClear={() => {
                setRecycleApplied('')
                setRecyclePage(1)
              }}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  setRecycleApplied(recycleKeyword.trim())
                  setRecyclePage(1)
                }
              }}
            />
            <Button size="sm" variant="default" onClick={() => setConfirmRecycle({ type: 'clear' })}>
              清空回收站
            </Button>
          </div>
          <div className="pm-card overflow-hidden">
            <DataTable
              data={recycle.list}
              loading={recycleLoading}
              rowKey="id"
              selectable
              selectedKeys={recycleSelected}
              onSelectionChange={setRecycleSelected}
              columns={[
                { key: 'caseNo', title: 'ID', width: 96 },
                { key: 'title', title: '用例名称', ellipsis: true },
                { key: 'moduleName', title: '所属模块', width: 150, ellipsis: true, render: (r) => <span className="text-ink-3">{r.moduleName || '未分类'}</span> },
                { key: 'deletedBy', title: '删除人', width: 110, render: (r) => <span className="text-ink-3">{r.deletedBy || '—'}</span> },
                { key: 'deletedTime', title: '删除时间', width: 150, render: (r) => <span className="tabular-nums text-ink-3">{fmtTime(r.deletedTime)}</span> },
              ]}
              emptyText="回收站是空的"
              footer={
                <div className="px-3">
                  <Pagination
                    total={recycle.total}
                    page={recyclePage}
                    pageSize={recycleSize}
                    onChange={setRecyclePage}
                    onPageSizeChange={(s) => {
                      setRecycleSize(s)
                      setRecyclePage(1)
                    }}
                  />
                </div>
              }
            />
          </div>
        </div>
      )}

      {activeTab === 'danger' && (
        <div className="max-w-[720px] rounded-[6px] border border-danger/40 bg-danger/5 p-6">
          <p className="text-[15px] font-semibold text-danger">删除用例库</p>
          <p className="mt-2 text-[13px] leading-6 text-ink-2">
            删除后，用例库内的功能模块、用例与回收站记录将一并删除，无法恢复；已加入测试计划的用例快照、已生成的测试报告不受影响。
          </p>
          <Button variant="danger" className="mt-4" icon={Trash2} onClick={() => setDeleteLibOpen(true)}>
            删除用例库
          </Button>
        </div>
      )}

      {/* 属性弹窗 */}
      <Modal
        open={!!propertyModal}
        onClose={() => setPropertyModal(null)}
        title={propertyModal?.id ? '编辑用例属性' : '新建用例属性'}
        width={560}
        footer={
          <>
            <Button variant="default" onClick={() => setPropertyModal(null)}>
              取消
            </Button>
            <Button loading={savingProperty} onClick={saveProperty}>
              保存
            </Button>
          </>
        }
      >
        {propertyModal && (
          <>
            <Field label="属性名称" required labelWidth={90}>
              <Input
                value={propertyModal.name}
                maxLength={64}
                disabled={propertyModal.systemFlag === 1}
                onChange={(e) => setPropertyModal((m) => ({ ...m, name: e.target.value }))}
                placeholder="例如：模块标签"
              />
            </Field>
            <Field label="属性类型" required labelWidth={90}>
              <Select
                value={propertyModal.propType}
                onChange={(v) => setPropertyModal((m) => ({ ...m, propType: v || 'TEXT' }))}
                options={PROP_TYPE_OPTIONS}
                clearable={false}
              />
            </Field>
            {(propertyModal.propType === 'SELECT' || propertyModal.propType === 'MULTI_SELECT') && (
              <div className="mb-4 pl-[102px]">
                <div className="mb-1.5 flex items-center justify-between">
                  <span className="text-[13px] font-medium text-ink-2">选项</span>
                  <Button
                    size="xs"
                    variant="text"
                    icon={Plus}
                    onClick={() =>
                      setPropertyModal((m) => ({ ...m, options: [...(m.options || []), { value: '', label: '' }] }))
                    }
                  >
                    添加选项
                  </Button>
                </div>
                {(propertyModal.options || []).length === 0 && <p className="text-xs text-ink-4">暂无选项，点「添加选项」新增</p>}
                {(propertyModal.options || []).map((o, i) => (
                  <div key={i} className="mb-1.5 flex items-center gap-2">
                    <Input
                      className="w-[130px]"
                      value={o.value}
                      placeholder="选项值"
                      onChange={(e) =>
                        setPropertyModal((m) => ({
                          ...m,
                          options: m.options.map((x, idx) => (idx === i ? { ...x, value: e.target.value } : x)),
                        }))
                      }
                    />
                    <Input
                      className="flex-1"
                      value={o.label}
                      placeholder="显示名称"
                      onChange={(e) =>
                        setPropertyModal((m) => ({
                          ...m,
                          options: m.options.map((x, idx) => (idx === i ? { ...x, label: e.target.value } : x)),
                        }))
                      }
                    />
                    <IconButton
                      icon={Trash2}
                      size={26}
                      tip="删除选项"
                      onClick={() => setPropertyModal((m) => ({ ...m, options: m.options.filter((_, idx) => idx !== i) }))}
                    />
                  </div>
                ))}
              </div>
            )}
            <Field label="是否必填" labelWidth={90}>
              <Switch
                checked={propertyModal.required}
                onChange={(v) => setPropertyModal((m) => ({ ...m, required: v }))}
                label={propertyModal.required ? '必填' : '非必填'}
              />
            </Field>
            <Field label="启用状态" labelWidth={90}>
              <Switch
                checked={propertyModal.enabled}
                onChange={(v) => setPropertyModal((m) => ({ ...m, enabled: v }))}
                label={propertyModal.enabled ? '启用' : '停用'}
              />
            </Field>
            <Field label="排序" labelWidth={90}>
              <Input
                type="number"
                value={propertyModal.sortNo}
                onChange={(e) => setPropertyModal((m) => ({ ...m, sortNo: e.target.value }))}
              />
            </Field>
            {propertyModal.systemFlag === 1 && <p className="pl-[102px] text-2xs text-ink-4">系统属性不可修改名称与类型，可调整选项、是否必填与启用状态。</p>}
          </>
        )}
      </Modal>

      <ConfirmModal
        open={!!deletingProperty}
        onClose={() => setDeletingProperty(null)}
        onConfirm={removeProperty}
        title="删除属性"
        content={`确定删除自定义属性「${deletingProperty?.name || ''}」吗？删除后各属性配置中不再包含该属性，已填写的值不再展示。`}
        danger
        confirmText="删除"
      />

      {/* 属性配置弹窗 */}
      <Modal
        open={!!configModal}
        onClose={() => setConfigModal(null)}
        title={configModal?.id ? '编辑属性配置' : '新建属性配置'}
        width={520}
        footer={
          <>
            <Button variant="default" onClick={() => setConfigModal(null)}>
              取消
            </Button>
            <Button loading={savingConfig} onClick={saveConfig}>
              保存
            </Button>
          </>
        }
      >
        {configModal && (
          <>
            <Field label="配置名称" required>
              <Input
                value={configModal.name}
                maxLength={64}
                onChange={(e) => setConfigModal((c) => ({ ...c, name: e.target.value }))}
                placeholder="例如：精简配置"
              />
            </Field>
            <div className="mb-2 text-[13px] font-medium text-ink-2">包含的属性</div>
            <div className="max-h-[300px] overflow-y-auto rounded-[8px] border border-line-3">
              {properties.map((p) => {
                const sys = p.systemFlag === 1
                const checked = sys || (configModal.propertyIds || []).includes(p.id)
                return (
                  <div key={p.id} className="flex items-center gap-2 border-b border-line-3 px-3 py-2 last:border-b-0">
                    <Checkbox checked={checked} disabled={sys} onChange={(v) => toggleConfigProperty(p.id, v)} />
                    <span className="flex-1 text-[13px] text-ink-1">{p.name}</span>
                    <span className="text-xs text-ink-4">{PROP_TYPE[p.propType] || p.propType}</span>
                    {sys && <Tag tone="info">系统</Tag>}
                  </div>
                )
              })}
            </div>
            <p className="mt-2 text-2xs leading-5 text-ink-4">配置变化会在已应用该配置的用例库立即生效；系统属性固定包含，不可取消。</p>
          </>
        )}
      </Modal>

      <ConfirmModal
        open={!!deletingConfig}
        onClose={() => setDeletingConfig(null)}
        onConfirm={removeConfig}
        title="删除属性配置"
        content={`确定删除属性配置「${deletingConfig?.name || ''}」吗？`}
        danger
        confirmText="删除"
      />

      <ConfirmModal
        open={!!confirmRecycle}
        onClose={() => setConfirmRecycle(null)}
        onConfirm={doPurge}
        title={confirmRecycle?.type === 'clear' ? '清空回收站' : '彻底删除用例'}
        content={
          confirmRecycle?.type === 'clear'
            ? '确定清空回收站吗？回收站内所有用例将被彻底删除，无法恢复。'
            : `确定彻底删除选中的 ${confirmRecycle?.ids?.length || 0} 条用例吗？彻底删除后无法恢复。`
        }
        danger
        confirmText={confirmRecycle?.type === 'clear' ? '清空' : '彻底删除'}
      />

      <ConfirmModal
        open={deleteLibOpen}
        onClose={() => !deletingLib && setDeleteLibOpen(false)}
        onConfirm={deleteLibrary}
        title="删除用例库"
        content={`确定删除用例库「${libraryName}」吗？用例库内的模块、用例与回收站记录将一并删除，已加入测试计划的快照不受影响。`}
        danger
        confirmText="删除"
      />
    </Page>
  )
}