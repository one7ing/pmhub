import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Plus, Star } from 'lucide-react'
import { Button, DataTable, Empty, Page, PageHeader, Tag, Tabs, toast } from '@/ui'
import { testLibraryFavoriteApi, testLibraryListApi, testOverviewApi, testPropertyConfigListApi } from '@/api/test'
import { useProjectStore } from '@/store/project'
import { LibraryFormModal, PlanFormModal } from './components'
import { PLAN_STATUS, fmtTime, passRateText } from './shared.jsx'

/** 概览：我负责的 / 未完成的测试计划 + 团队共享用例库 */
export default function Overview() {
  const navigate = useNavigate()
  const projectId = useProjectStore((s) => s.projectId)
  const [tab, setTab] = useState('mine')
  const [data, setData] = useState({ myPlans: [], openPlans: [], libraries: [] })
  const [loading, setLoading] = useState(false)
  const [planOpen, setPlanOpen] = useState(false)
  const [libOpen, setLibOpen] = useState(false)
  const [configs, setConfigs] = useState([])

  const load = useCallback(() => {
    setLoading(true)
    testOverviewApi(projectId || undefined)
      .then((r) => setData({ myPlans: r?.myPlans || [], openPlans: r?.openPlans || [], libraries: r?.libraries || [] }))
      .catch(() => setData({ myPlans: [], openPlans: [], libraries: [] }))
      .finally(() => setLoading(false))
  }, [projectId])

  useEffect(() => {
    load()
  }, [load])

  const toggleFavorite = async (lib) => {
    try {
      await testLibraryFavoriteApi(lib.id, !lib.favorite)
      setData((d) => ({
        ...d,
        libraries: d.libraries.map((l) => (l.id === lib.id ? { ...l, favorite: !lib.favorite } : l)),
      }))
    } catch {
      /* 请求层已提示 */
    }
  }

  const openCreateLibrary = () => {
    testPropertyConfigListApi()
      .then((r) => setConfigs(Array.isArray(r) ? r : []))
      .catch(() => setConfigs([]))
    setLibOpen(true)
  }

  const plans = tab === 'mine' ? data.myPlans : data.openPlans

  const planColumns = [
    {
      key: 'name',
      title: '计划名称',
      ellipsis: true,
      render: (r) => (
        <Link to={`/test/plans/${r.id}`} className="text-ink-1 hover:text-brand-500" onClick={(e) => e.stopPropagation()}>
          {r.name}
        </Link>
      ),
    },
    {
      key: 'ownerNames',
      title: '负责人',
      width: 140,
      ellipsis: true,
      render: (r) => <span className="text-ink-3">{r.ownerNames || r.ownerName || '—'}</span>,
    },
    {
      key: 'status',
      title: '状态',
      width: 84,
      render: (r) => (
        <Tag tone={PLAN_STATUS[r.status]?.tone || 'default'} dot>
          {PLAN_STATUS[r.status]?.label || r.status}
        </Tag>
      ),
    },
    {
      key: 'passRate',
      title: '通过率',
      width: 84,
      align: 'right',
      render: (r) => <span className="tabular-nums text-ink-2">{passRateText(r.passRate)}</span>,
    },
    {
      key: 'executed',
      title: '已测用例',
      width: 88,
      align: 'right',
      render: (r) => (
        <span className="tabular-nums text-ink-3">
          {Number(r.caseExecuted || 0)}/{Number(r.caseTotal || 0)}
        </span>
      ),
    },
  ]

  const libColumns = [
    {
      key: 'name',
      title: '用例库名称',
      ellipsis: true,
      render: (r) => (
        <span className="flex min-w-0 items-center gap-1.5">
          <button
            type="button"
            title={r.favorite ? '取消收藏' : '收藏'}
            onClick={(e) => {
              e.stopPropagation()
              toggleFavorite(r)
            }}
            className={`shrink-0 ${r.favorite ? 'text-warning' : 'text-ink-4 hover:text-warning'}`}
          >
            <Star size={15} strokeWidth={1.9} fill={r.favorite ? 'currentColor' : 'none'} />
          </button>
          <Link to={`/test/cases/${r.id}`} className="truncate text-ink-1 hover:text-brand-500" onClick={(e) => e.stopPropagation()}>
            {r.name}
          </Link>
        </span>
      ),
    },
    {
      key: 'caseCount',
      title: '用例数',
      width: 76,
      align: 'right',
      render: (r) => <span className="tabular-nums text-ink-2">{Number(r.caseCount || 0)}</span>,
    },
    {
      key: 'updatedTime',
      title: '更新时间',
      width: 132,
      render: (r) => <span className="text-xs tabular-nums text-ink-4">{fmtTime(r.updatedTime || r.createdTime)}</span>,
    },
  ]

  return (
    <Page>
      <PageHeader title="测试管理 / 概览" description="查看我负责与未完成的测试计划，进入团队共享用例库维护测试用例。" />

      <div className="grid grid-cols-1 gap-5 xl:grid-cols-2">
        <section className="pm-card flex min-w-0 flex-col">
          <div className="flex items-center justify-between gap-3 border-b border-line-3 px-5">
            <Tabs
              bordered={false}
              value={tab}
              onChange={setTab}
              items={[
                { key: 'mine', label: '我负责的', count: data.myPlans.length },
                { key: 'open', label: '未完成的', count: data.openPlans.length },
              ]}
            />
            <Button size="sm" icon={Plus} onClick={() => setPlanOpen(true)}>
              新建测试计划
            </Button>
          </div>
          <DataTable
            data={plans}
            loading={loading}
            rowKey="id"
            columns={planColumns}
            onRowClick={(r) => navigate(`/test/plans/${r.id}`)}
            emptyText="暂无测试计划，点右上角「新建测试计划」开始"
            footer={
              plans.length > 0 ? (
                <div className="px-4 py-2 text-xs text-ink-4">共 {plans.length} 个测试计划{tab === 'open' && projectId ? '（按顶栏当前项目筛选）' : ''}</div>
              ) : undefined
            }
          />
        </section>

        <section className="pm-card flex min-w-0 flex-col">
          <div className="flex h-[45px] items-center justify-between gap-3 border-b border-line-3 px-5">
            <span className="text-[14px] font-semibold text-ink-1">用例库</span>
            <Button size="sm" icon={Plus} onClick={openCreateLibrary}>
              新建用例库
            </Button>
          </div>
          <DataTable
            data={data.libraries}
            loading={loading}
            rowKey="id"
            columns={libColumns}
            onRowClick={(r) => navigate(`/test/cases/${r.id}`)}
            emptyText="暂无共享用例库，点右上角「新建用例库」开始"
            footer={
              data.libraries.length > 0 ? (
                <div className="px-4 py-2 text-xs text-ink-4">团队共享用例库，所有成员默认可见</div>
              ) : undefined
            }
          />
        </section>
      </div>

      {data.libraries.length === 0 && data.myPlans.length === 0 && !loading && (
        <div className="py-4">
          <Empty text="还没有测试数据" description="先新建用例库维护用例，再新建测试计划组织执行" />
        </div>
      )}

      <PlanFormModal
        open={planOpen}
        onClose={() => setPlanOpen(false)}
        defaultProjectId={projectId}
        onSaved={(id) => {
          if (id) navigate(`/test/plans/${id}`)
          else load()
        }}
      />
      <LibraryFormModal
        open={libOpen}
        onClose={() => setLibOpen(false)}
        configs={configs}
        onSaved={(id) => {
          if (id) navigate(`/test/cases/${id}`)
        }}
      />
    </Page>
  )
}