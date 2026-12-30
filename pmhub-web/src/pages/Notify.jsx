import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { CheckCheck, MailOpen } from 'lucide-react'
import { Page, PageHeader, Toolbar, Button, CircleIcon, CircleLabel, Tabs, SearchInput, DataTable, toast } from '@/ui'
import { notifyPageApi, notifyStatsApi, notifyReadApi, notifyHandleApi, taskListApi, applyTodoApi } from '@/api/task'
import { projectListApi } from '@/api/project'
import { workflowNotifyPageApi, workflowUnreadApi, workflowReadApi } from '@/api/notifyAdmin'
import { fromNow } from '@/lib/format'
import { cn } from '@/lib/cn'

/** 提醒类型 → 实心圆形图标名（左侧提醒图标与「类型」列共用） */
const TYPE_ICON = {
  deadline: 'clockAmber',
  overdue: 'warnDanger',
  audit: 'clipboardBlue',
  milestone: 'flag',
  system: 'info',
}
/** 工作流通知业务类型映射，避免页面直接展示后端枚举编码 */
const WORKFLOW_BIZ = {
  APPLY_TODO: { label: '审批待办', icon: 'bell' },
  APPLY_REJECT: { label: '审批驳回', icon: 'cross' },
  APPLY_PASS: { label: '审批通过', icon: 'check' },
}

export default function Notify() {
  const navigate = useNavigate()
  const [tab, setTab] = useState('all')
  const [rows, setRows] = useState([])
  const [stats, setStats] = useState(null)
  const [loading, setLoading] = useState(true)
  const [kw, setKw] = useState('')
  const [selected, setSelected] = useState([])
  const [wfRows, setWfRows] = useState([])
  const [wfUnread, setWfUnread] = useState(0)
  // 工作流通知单独一个 loading，避免切换页签时把另一张表也打成骨架屏
  const [wfLoading, setWfLoading] = useState(false)
  // 当前用户真实可见/可办的数据范围，用于过滤掉指向不存在数据的提醒
  const [scope, setScope] = useState(null)

  useEffect(() => {
    Promise.all([
      taskListApi({ pageNum: 1, pageSize: 500 }),
      applyTodoApi({ pageNum: 1, pageSize: 500 }),
      projectListApi({ pageNum: 1, pageSize: 500, type: 'my' }),
    ])
      .then(([t, a, p]) => {
        setScope({
          taskIds: new Set((t?.list || []).map((x) => String(x.taskId))),
          todoIds: new Set((a?.list || a?.rows || []).map((x) => String(x.id))),
          projectIds: new Set((p?.list || []).map((x) => String(x.projectId))),
        })
      })
      .catch(() => setScope({ taskIds: new Set(), todoIds: new Set(), projectIds: new Set() }))
  }, [])

  // 只保留目标数据在当前用户范围内存在的提醒，避免“去处理/去审批”跳过去没有数据
  const inScope = (n) => {
    if (!scope) return true
    if (n.type === 'overdue' || n.type === 'deadline') {
      // 历史提醒关联的项目已被删除时不再展示
      return !n.projectId || scope.projectIds.has(String(n.projectId))
    }
    if (n.type === 'audit') return scope.todoIds.has(String(n.bizId))
    if (n.type === 'milestone') {
      if (n.projectId) return scope.projectIds.has(String(n.projectId))
      return scope.taskIds.has(String(n.taskId))
    }
    return true
  }

  const loadWorkflow = () => {
    setWfLoading(true)
    Promise.all([
      workflowNotifyPageApi({ pageNum: 1, pageSize: 100 }),
      workflowUnreadApi(),
    ])
      .then(([r, u]) => {
        setWfRows(r?.rows || r?.list || [])
        setWfUnread(Number(u?.data ?? u ?? 0))
      })
      .catch(() => setWfRows([]))
      .finally(() => setWfLoading(false))
  }

  const load = () => {
    setLoading(true)
    // 一次性取全量，页签内的类型/未读过滤在前端完成：
    // 后端 notify/page 按 notifyType 枚举过滤，页面用的 deadline/audit 等语义值传下去不生效
    notifyPageApi({ pageNum: 1, pageSize: 200 })
      .then((r) => setRows(r?.list || []))
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
    notifyStatsApi({}).then(setStats).catch(() => {})
  }

  // 全量数据只在进入页面时拉一次；页签切换是纯前端过滤，不重新请求，避免骨架屏闪一下
  useEffect(() => {
    if (tab === 'workflow') loadWorkflow()
    else load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab === 'workflow'])

  /** 页签 → 前端过滤条件，保证「未读/截止预警」等页签只显示对应数据 */
  const byTab = (n) => {
    if (tab === 'unread') return !n.read
    if (tab === 'overdue') return n.type === 'overdue'
    if (tab === 'deadline') return n.type === 'deadline'
    if (tab === 'audit') return n.type === 'audit'
    return true
  }

  const scoped = rows.filter(inScope)
  const tabbed = scoped.filter(byTab)
  const list = kw ? tabbed.filter((n) => n.title.includes(kw) || n.content.includes(kw)) : tabbed

  const go = (n, path) => {
    notifyReadApi([n.id]).catch(() => {})
    navigate(path)
  }

  /** 提醒操作列：关联项目已被删除时不再提供跳转入口 */
  const renderAction = (n) => {
    const projectGone = !!n.projectId && scope && !scope.projectIds.has(String(n.projectId))
    if (n.type === 'overdue' || n.type === 'deadline') {
      if (projectGone) return <span className="text-xs text-ink-4">项目已删除</span>
      return <Button variant="text" onClick={() => go(n, n.projectId ? `/projects/${n.projectId}` : '/projects')}>查看项目</Button>
    }
    if (n.type === 'audit') {
      return <Button variant="text" onClick={() => go(n, `/apply?tab=todo&highlight=${encodeURIComponent(n.bizId || '')}`)}>去审批</Button>
    }
    if (n.type === 'milestone') {
      if (projectGone) return <span className="text-xs text-ink-4">项目已删除</span>
      return <Button variant="text" onClick={() => go(n, `/projects/${n.projectId}?highlight=${encodeURIComponent(n.taskId || n.bizId || '')}`)}>查看</Button>
    }
    return <Button variant="text" onClick={() => go(n, '/ledger')}>查看</Button>
  }

  const batch = async (fn, label) => {
    if (!selected.length) return toast.warning('请先选择提醒')
    await fn(selected)
    toast.success(label)
    setSelected([])
    load()
  }

  return (
    <Page>
      <PageHeader
        title="提醒中心"
        description="审批待办、历史工作项提醒与工作流通知，按重要程度集中处理。"
        extra={
          <>
            <Button variant="default" icon={MailOpen} onClick={() => batch(notifyReadApi, '已标记为已读')}>
              标记已读
            </Button>
            <Button variant="primary" icon={CheckCheck} onClick={() => batch(notifyHandleApi, '已标记为已处理')}>
              批量处理
            </Button>
          </>
        }
        tabs={
          <Tabs
            bordered={false}
            value={tab}
            onChange={setTab}
            items={[
              { key: 'all', label: '全部', count: scoped.length },
              { key: 'unread', label: '未读', count: scoped.filter((n) => !n.read).length },
              { key: 'overdue', label: '历史逾期' },
              { key: 'deadline', label: '历史临期' },
              { key: 'audit', label: '审批待办' },
              { key: 'workflow', label: '工作流通知', count: wfUnread || undefined },
            ]}
          />
        }
      />

      <Toolbar className="mt-3">
        <SearchInput
          value={kw}
          onChange={setKw}
          placeholder="搜索提醒内容"
          className="w-[260px]"
        />
        <span className="text-xs text-ink-4">
          未处理 <span className="tabular-nums text-ink-2">{scoped.filter((n) => !n.handled).length}</span> 条
        </span>
        {selected.length > 0 && (
          <span className="ml-auto text-xs text-brand-500">已选 {selected.length} 条</span>
        )}
      </Toolbar>

      {tab === 'workflow' ? (
        <div className="mt-3 pm-card overflow-hidden">
          <DataTable
            data={wfRows}
            loading={wfLoading}
            rowKey="id"
            minWidth={900}
            emptyText="暂无工作流通知"
            columns={[
              { key: 'title', title: '通知', render: (n) => <div><p className={`text-sm ${Number(n.readFlag) === 1 ? 'text-ink-3' : 'text-ink-1'}`}>{n.title}</p><p className="mt-0.5 line-clamp-1 text-xs text-ink-4">{n.content}</p></div> },
              { key: 'bizType', title: '业务', width: 140, render: (n) => <CircleLabel icon={WORKFLOW_BIZ[n.bizType]?.icon || 'info'}>{WORKFLOW_BIZ[n.bizType]?.label || n.bizType || '通知'}</CircleLabel> },
              { key: 'createdTime', title: '时间', width: 150, render: (n) => <span className="text-xs text-ink-4">{n.createdTime || n.createdAt}</span> },
              { key: 'readFlag', title: '状态', width: 90, render: (n) => {
                const read = Number(n.readFlag) === 1
                return <CircleLabel icon={read ? 'checkGray' : 'mail'}>{read ? '已读' : '未读'}</CircleLabel>
              } },
              { key: 'op', title: '操作', width: 100, align: 'right', render: (n) => Number(n.readFlag) === 1 ? null : <Button variant="text" onClick={async () => { await workflowReadApi(n.id); toast.success('已标记已读'); loadWorkflow() }}>标记已读</Button> },
            ]}
          />
        </div>
      ) : (
      <div className="mt-3 pm-card overflow-hidden">
        <DataTable
          data={list}
          loading={loading}
          rowKey="id"
          selectable
          selectedKeys={selected}
          onSelectionChange={setSelected}
          minWidth={900}
          emptyText={tab === 'unread' ? '没有未读提醒' : tab === 'audit' ? '没有待审批事项' : tab === 'overdue' ? '没有历史任务逾期提醒' : tab === 'deadline' ? '没有历史任务临期提醒' : '没有提醒'}
          columns={[
            {
              key: 'title',
              title: '提醒',
              render: (n) => {
                return (
                  <div className="flex items-start gap-3 py-1">
                    <CircleIcon name={TYPE_ICON[n.type] || 'bell'} size={16} className="mt-0.5" />
                    <div className="min-w-0">
                      <p className="flex items-center gap-1.5">
                        {!n.read && <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-red-500" />}
                        <span className={cn('truncate text-sm', n.read ? 'text-ink-3' : 'text-ink-1')}>{n.title}</span>
                      </p>
                      <p className="mt-0.5 line-clamp-1 text-xs text-ink-4">{n.content}</p>
                    </div>
                  </div>
                )
              },
            },
            { key: 'typeName', title: '类型', width: 100, render: (n) => <CircleLabel icon={TYPE_ICON[n.type] || 'bell'}>{n.typeName}</CircleLabel> },
            { key: 'projectName', title: '关联项目', width: 240, render: (n) => <span className="truncate text-xs text-ink-3">{n.projectName}</span> },
            { key: 'createdAt', title: '时间', width: 110, render: (n) => <span className="text-xs text-ink-4">{fromNow(n.createdAt)}</span> },
            {
              key: 'handled', title: '状态', width: 90,
              render: (n) => <CircleLabel icon={n.handled ? 'check' : 'warn'}>{n.handled ? '已处理' : '待处理'}</CircleLabel>,
            },
            {
              key: 'op', title: '操作', width: 110, align: 'right',
              render: (n) => (
                <div className="flex justify-end gap-1">
                  {renderAction(n)}
                </div>
              ),
            },
          ]}
        />
      </div>
      )}
    </Page>
  )
}
