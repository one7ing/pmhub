import { useEffect, useRef, useState } from 'react'
import { Plus, RefreshCw, Download, KeyRound, History, LogIn, Upload } from 'lucide-react'
import {
  Page,
  PageHeader,
  Toolbar,
  Button,
  DataTable,
  Tag,
  Pagination,
  SearchInput,
  Select,
  Modal,
  Field,
  Input,
  Textarea,
  Tabs,
  toast,
} from '@/ui'
import { fmtDate } from '@/lib/format'
import ExportButton from '@/components/file/ExportButton'
import {
  configListApi, configAddApi, configEditApi, configDeleteApi, configRefreshApi, configExportApi,
  operLogListApi, operLogDeleteApi, operLogCleanApi, operLogExportApi,
  loginLogListApi, loginLogDeleteApi, loginLogCleanApi, loginLogUnlockApi, loginLogExportApi,
} from '@/api/systemAdmin'
import { systemFileUploadApi, systemFilesUploadApi } from '@/api/systemFile'
import { useAuthStore } from '@/store/auth'

const TABS = [
  { key: 'config', label: '参数配置', icon: KeyRound, perm: 'system:config:list' },
  { key: 'operlog', label: '操作日志', icon: History, perm: 'monitor:operlog:list' },
  { key: 'loginlog', label: '登录日志', icon: LogIn, perm: 'monitor:logininfor:list' },
  { key: 'files', label: '文件上传', icon: Upload, perm: 'system:config:list' },
]

const rowsOf = (r) => r?.rows || r?.list || (Array.isArray(r) ? r : [])

const BUSINESS_TYPE_LABEL = {
  0: '其它',
  1: '新增',
  2: '修改',
  3: '删除',
  4: '授权',
  5: '导出',
  6: '导入',
  7: '强退',
  8: '生成代码',
  9: '清空数据',
}

function ListFooter({ page, pageSize, total, onPage, onSize }) {
  return (
    <div className="px-3">
      <Pagination total={total} page={page} pageSize={pageSize} onChange={onPage} onPageSizeChange={onSize} />
    </div>
  )
}

export default function SystemSettings() {
  const roleList = useAuthStore((s) => s.roles)
  const permissionList = useAuthStore((s) => s.permissions)
  const isAdmin = roleList.includes('admin') || permissionList.includes('*:*:*')
  const visibleTabs = TABS.filter((t) => isAdmin || permissionList.includes(t.perm))
  const [tab, setTab] = useState('config')

  useEffect(() => {
    if (visibleTabs.length > 0 && !visibleTabs.some((t) => t.key === tab)) {
      setTab(visibleTabs[0].key)
    }
  }, [tab, roleList, permissionList])

  return (
    <Page>
      <PageHeader
        title="系统配置"
        description="参数配置、文件上传与审计日志统一维护；上传文件请在文件管理中心查看。"
        tabs={visibleTabs.length > 0 ? <Tabs items={visibleTabs} value={tab} onChange={setTab} className="mt-2" /> : null}
      />
      {visibleTabs.length === 0 && (
        <div className="mt-4 pm-card p-8 text-center text-sm text-ink-3">当前账号没有系统配置的访问权限</div>
      )}
      {visibleTabs.length > 0 && tab === 'config' && <ConfigPanel />}
      {visibleTabs.length > 0 && tab === 'operlog' && <OperLogPanel />}
      {visibleTabs.length > 0 && tab === 'loginlog' && <LoginLogPanel />}
      {visibleTabs.length > 0 && tab === 'files' && <FileUploadPanel />}
    </Page>
  )
}

function ConfigPanel() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [kw, setKw] = useState('')
  const [loading, setLoading] = useState(true)
  const [editing, setEditing] = useState(null)
  const [open, setOpen] = useState(false)

  const load = async (override = {}) => {
    setLoading(true)
    try {
      const r = await configListApi({
        pageNum: override.pageNum ?? page,
        pageSize: override.pageSize ?? pageSize,
        configName: override.configName ?? kw,
      })
      setRows(rowsOf(r))
      setTotal(Number(r?.total || 0))
    } catch { setRows([]) } finally { setLoading(false) }
  }
  useEffect(() => { load() }, [pageSize])

  const del = async (row) => {
    if (!confirm(`删除参数「${row.configName}」？`)) return
    await configDeleteApi(row.configId)
    toast.success('已删除')
    load()
  }

  return (
    <>
      <Toolbar className="mt-3">
        <SearchInput value={kw} onChange={setKw} onKeyDown={(e) => e.key === 'Enter' && load({ pageNum: 1 })} placeholder="参数名称 / 键名" className="w-[220px]" />
        <Button icon={RefreshCw} onClick={async () => { await configRefreshApi(); toast.success('缓存已刷新') }}>刷新缓存</Button>
        <ExportButton icon={Download} action={() => configExportApi({ configName: kw })} successText="导出任务已创建，可在任务中心查看/下载">导出</ExportButton>
        <Button variant="primary" icon={Plus} className="ml-auto" onClick={() => { setEditing(null); setOpen(true) }}>新增参数</Button>
      </Toolbar>
      <div className="mt-3 pm-card overflow-hidden">
        <DataTable
          data={rows} loading={loading} rowKey="configId" minWidth={980}
          columns={[
            { key: 'configName', title: '参数名称', width: 200 },
            { key: 'configKey', title: '参数键名', width: 220, render: (r) => <span className="font-mono text-xs text-ink-3">{r.configKey}</span> },
            { key: 'configValue', title: '参数值', render: (r) => <span className="line-clamp-1 text-xs text-ink-2">{r.configValue}</span> },
            { key: 'configType', title: '类型', width: 90, render: (r) => <Tag>{r.configType === 'Y' ? '系统内置' : '自定义'}</Tag> },
            { key: 'createTime', title: '创建时间', width: 150, render: (r) => <span className="text-xs text-ink-4">{fmtDate(r.createTime, 'YYYY-MM-DD HH:mm')}</span> },
            { key: 'op', title: '操作', width: 130, align: 'right', render: (r) => <div className="flex justify-end gap-1"><Button variant="text" onClick={() => { setEditing(r); setOpen(true) }}>编辑</Button><Button variant="text" onClick={() => del(r)}>删除</Button></div> },
          ]}
          footer={<ListFooter page={page} pageSize={pageSize} total={total} onPage={(p) => { setPage(p); load({ pageNum: p }) }} onSize={(s) => { setPageSize(s); setPage(1) }} />}
        />
      </div>
      <ConfigModal open={open} row={editing} onClose={() => setOpen(false)} onDone={() => { setOpen(false); load() }} />
    </>
  )
}

function ConfigModal({ open, row, onClose, onDone }) {
  const [form, setForm] = useState({})
  const [saving, setSaving] = useState(false)
  useEffect(() => {
    if (open) setForm(row || { configName: '', configKey: '', configValue: '', configType: 'N', remark: '' })
  }, [open, row])
  const submit = async () => {
    if (!form.configName || !form.configKey || !form.configValue) return toast.warning('名称、键名、参数值必填')
    setSaving(true)
    try {
      if (row) await configEditApi(form); else await configAddApi(form)
      toast.success('已保存'); onDone()
    } finally { setSaving(false) }
  }
  return (
    <Modal open={open} onClose={onClose} title={row ? '编辑参数' : '新增参数'} width={560}
      footer={<><Button onClick={onClose}>取消</Button><Button variant="primary" loading={saving} onClick={submit}>保存</Button></>}>
      <Field label="参数名称" required><Input value={form.configName || ''} onChange={(e) => setForm((f) => ({ ...f, configName: e.target.value }))} /></Field>
      <Field label="参数键名" required><Input value={form.configKey || ''} onChange={(e) => setForm((f) => ({ ...f, configKey: e.target.value }))} placeholder="例如 project.review.passScore" /></Field>
      <Field label="参数值" required><Input value={form.configValue || ''} onChange={(e) => setForm((f) => ({ ...f, configValue: e.target.value }))} /></Field>
      <Field label="类型"><Select value={form.configType || 'N'} onChange={(v) => setForm((f) => ({ ...f, configType: v }))} options={[{ label: '自定义', value: 'N' }, { label: '系统内置', value: 'Y' }]} clearable={false} /></Field>
      <Field label="备注"><Textarea rows={2} value={form.remark || ''} onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))} /></Field>
    </Modal>
  )
}

function OperLogPanel() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [kw, setKw] = useState('')
  const [loading, setLoading] = useState(true)
  const [selected, setSelected] = useState([])
  const load = async (override = {}) => {
    setLoading(true)
    try {
      const r = await operLogListApi({ pageNum: override.pageNum ?? page, pageSize: override.pageSize ?? pageSize, operName: kw })
      setRows(rowsOf(r)); setTotal(Number(r?.total || 0))
    } catch { setRows([]) } finally { setLoading(false) }
  }
  useEffect(() => { load() }, [pageSize])
  return (
    <>
      <Toolbar className="mt-3">
        <SearchInput value={kw} onChange={setKw} onKeyDown={(e) => e.key === 'Enter' && load({ pageNum: 1 })} placeholder="操作人" className="w-[200px]" />
        <ExportButton icon={Download} action={() => operLogExportApi({ operName: kw })} successText="导出任务已创建，可在任务中心查看/下载">导出</ExportButton>
        <Button disabled={!selected.length} onClick={async () => { if (!confirm(`删除选中的 ${selected.length} 条日志？`)) return; await operLogDeleteApi(selected.join(',')); setSelected([]); toast.success('已删除'); load() }}>删除选中</Button>
        <Button className="ml-auto" onClick={async () => { if (!confirm('清空全部操作日志？')) return; await operLogCleanApi(); toast.success('已清空'); load() }}>清空</Button>
      </Toolbar>
      <div className="mt-3 pm-card overflow-hidden">
        <DataTable data={rows} loading={loading} rowKey="operId" minWidth={1000} selectable selectedKeys={selected} onSelectionChange={setSelected}
          columns={[
            { key: 'title', title: '操作模块', width: 160 },
            { key: 'businessType', title: '类型', width: 90, render: (r) => <Tag>{BUSINESS_TYPE_LABEL[Number(r.businessType)] || '其它'}</Tag> },
            { key: 'operName', title: '操作人', width: 120 },
            { key: 'requestMethod', title: '方法', width: 90, render: (r) => <span className="font-mono text-xs text-ink-3">{r.requestMethod}</span> },
            { key: 'operUrl', title: '请求地址', render: (r) => <span className="font-mono text-xs text-ink-3">{r.operUrl}</span> },
            { key: 'status', title: '结果', width: 80, render: (r) => <Tag tone={Number(r.status) === 0 ? 'success' : 'danger'}>{Number(r.status) === 0 ? '成功' : '失败'}</Tag> },
            { key: 'operTime', title: '时间', width: 150, render: (r) => <span className="text-xs text-ink-4">{fmtDate(r.operTime, 'YYYY-MM-DD HH:mm')}</span> },
          ]}
          footer={<ListFooter page={page} pageSize={pageSize} total={total} onPage={(p) => { setPage(p); load({ pageNum: p }) }} onSize={(s) => { setPageSize(s); setPage(1) }} />}
        />
      </div>
    </>
  )
}

function LoginLogPanel() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [kw, setKw] = useState('')
  const [loading, setLoading] = useState(true)
  const [selected, setSelected] = useState([])
  const load = async (override = {}) => {
    setLoading(true)
    try {
      const r = await loginLogListApi({ pageNum: override.pageNum ?? page, pageSize: override.pageSize ?? pageSize, userName: kw })
      setRows(rowsOf(r)); setTotal(Number(r?.total || 0))
    } catch { setRows([]) } finally { setLoading(false) }
  }
  useEffect(() => { load() }, [pageSize])
  return (
    <>
      <Toolbar className="mt-3">
        <SearchInput value={kw} onChange={setKw} onKeyDown={(e) => e.key === 'Enter' && load({ pageNum: 1 })} placeholder="登录账号" className="w-[200px]" />
        <ExportButton icon={Download} action={() => loginLogExportApi({ userName: kw })} successText="导出任务已创建，可在任务中心查看/下载">导出</ExportButton>
        <Button disabled={!selected.length} onClick={async () => { if (!confirm(`删除选中的 ${selected.length} 条日志？`)) return; await loginLogDeleteApi(selected.join(',')); setSelected([]); toast.success('已删除'); load() }}>删除选中</Button>
        <Button className="ml-auto" onClick={async () => { if (!confirm('清空全部登录日志？')) return; await loginLogCleanApi(); toast.success('已清空'); load() }}>清空</Button>
      </Toolbar>
      <div className="mt-3 pm-card overflow-hidden">
        <DataTable data={rows} loading={loading} rowKey="infoId" minWidth={1000} selectable selectedKeys={selected} onSelectionChange={setSelected}
          columns={[
            { key: 'userName', title: '账号', width: 140 },
            { key: 'ipaddr', title: 'IP', width: 140, render: (r) => <span className="font-mono text-xs text-ink-3">{r.ipaddr}</span> },
            { key: 'loginLocation', title: '登录地点', width: 150, render: (r) => r.loginLocation || '未知' },
            { key: 'browser', title: '浏览器', width: 120, render: (r) => r.browser || '未知' },
            { key: 'os', title: '系统', width: 120, render: (r) => r.os || '未知' },
            { key: 'status', title: '结果', width: 80, render: (r) => <Tag tone={r.status === '0' ? 'success' : 'danger'}>{r.status === '0' ? '成功' : '失败'}</Tag> },
            { key: 'msg', title: '提示', render: (r) => <span className="text-xs text-ink-3">{r.msg || '—'}</span> },
            { key: 'loginTime', title: '时间', width: 150, render: (r) => <span className="text-xs text-ink-4">{fmtDate(r.loginTime, 'YYYY-MM-DD HH:mm')}</span> },
            { key: 'op', title: '操作', width: 130, align: 'right', sticky: 'right', render: (r) => (
              <div className="flex justify-end gap-1">
                {r.status === '1' && <Button variant="text" onClick={async () => { if (!confirm(`解除账号 ${r.userName} 的登录锁定？`)) return; await loginLogUnlockApi(r.userName); toast.success('已解锁'); load() }}>解锁</Button>}
                <Button variant="text" onClick={async () => { if (!confirm('删除这条登录日志？')) return; await loginLogDeleteApi(r.infoId); toast.success('已删除'); load() }}>删除</Button>
              </div>
            ) },
          ]}
          footer={<ListFooter page={page} pageSize={pageSize} total={total} onPage={(p) => { setPage(p); load({ pageNum: p }) }} onSize={(s) => { setPageSize(s); setPage(1) }} />}
        />
      </div>
    </>
  )
}

function FileUploadPanel() {
  const [uploadedNames, setUploadedNames] = useState([])
  const [uploading, setUploading] = useState(false)
  const singleRef = useRef(null)
  const multiRef = useRef(null)

  const upload = async (e, many) => {
    const files = Array.from(e.target.files || [])
    e.target.value = ''
    if (!files.length) return
    setUploading(true)
    try {
      if (many) await systemFilesUploadApi(files)
      else await systemFileUploadApi(files[0])
      setUploadedNames(files.map((f) => f.name))
      toast.success(`已上传 ${files.length} 个文件`)
    } finally { setUploading(false) }
  }

  return (
    <div className="mt-3 pm-card p-4">
      <p className="text-[15px] font-medium text-ink-1">系统文件上传</p>
      <p className="mt-1 text-xs leading-6 text-ink-3">上传后的文件会登记到文件管理中心。请前往「系统管理 → 文件管理中心 → 系统文件」查看和下载。</p>
      <div className="mt-3 flex gap-2">
        <input ref={singleRef} type="file" className="hidden" onChange={(e) => upload(e, false)} />
        <input ref={multiRef} type="file" multiple className="hidden" onChange={(e) => upload(e, true)} />
        <Button icon={Upload} loading={uploading} onClick={() => singleRef.current?.click()}>上传单文件</Button>
        <Button icon={Upload} loading={uploading} onClick={() => multiRef.current?.click()}>批量上传</Button>
      </div>
      {uploadedNames.length > 0 && (
        <div className="mt-3 rounded border border-line-2 bg-surface-subtle p-3 text-xs leading-6 text-ink-2">
          <p className="text-ink-1">最近上传：</p>
          <ul className="mt-1 space-y-0.5">
            {uploadedNames.map((name, idx) => <li key={`${name}-${idx}`} className="break-all">{name}</li>)}
          </ul>
        </div>
      )}
    </div>
  )
}