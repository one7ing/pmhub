import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Plus, Trash2 } from 'lucide-react'
import {
  Button,
  ConfirmModal,
  DataTable,
  Page,
  PageHeader,
  Pagination,
  SearchInput,
  Select,
  Tabs,
  Tag,
  Toolbar,
  toast,
} from '@/ui'
import { testPlanDeleteApi, testPlanPageApi } from '@/api/test'
import { useProjectStore } from '@/store/project'
import { PlanFormModal } from './components'
import { PLAN_STATUS, DistributionBar, ExecProgress, fmtDate, passRateText, useStageOptions } from './shared.jsx'

const STATUS_TABS = [
  { key: '', label: '全部' },
  { key: 'NOT_STARTED', label: '未开始' },
  { key: 'IN_PROGRESS', label: '进行中' },
  { key: 'DONE', label: '已完成' },
]

/** 计划：测试计划列表 */
export default function Plans() {
  const navigate = useNavigate()
  const projectId = useProjectStore((s) => s.projectId)
  const projectName = useProjectStore((s) => s.projectName)
  const { options: stageOptions, labelOf: stageLabel } = useStageOptions()

  const [status, setStatus] = useState('')
  const [stage, setStage] = useState(null)
  const [sort, setSort] = useState('updatedTime')
  const [keyword, setKeyword] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [planOpen, setPlanOpen] = useState(false)
  const [deleting, setDeleting] = useState(null)
  const [stageRows, setStageRows] = useState([])

  const load = useCallback(() => {
    setLoading(true)
    testPlanPageApi({
      pageNum: page,
      pageSize,
      projectId: projectId || undefined,
      status: status || undefined,
      keyword: appliedKeyword || undefined,
      sort,
    })
      .then((r) => {
        setRows(r?.list || [])
        setTotal(Number(r?.total || 0))
      })
      .catch(() => {
        setRows([])
        setTotal(0)
      })
      .finally(() => setLoading(false))
  }, [page, pageSize, projectId, status, appliedKeyword, sort])

  // 测试阶段在前端过滤：按当前条件拉最多 200 条计划后过滤
  useEffect(() => {
    if (!stage) {
      setStageRows([])
      return
    }
    testPlanPageApi({
      pageNum: 1,
      pageSize: 200,
      projectId: projectId || undefined,
      status: status || undefined,
      keyword: appliedKeyword || undefined,
      sort,
    })
      .then((r) => setStageRows((r?.list || []).filter((p) => p.stage === stage)))
      .catch(() => setStageRows([]))
  }, [stage, projectId, status, appliedKeyword, sort])

  useEffect(() => {
    load()
  }, [load])

  const displayRows = stage ? stageRows : rows
  const displayTotal = stage ? stageRows.length : total

  const removePlan = async () => {
    if (!deleting) return
    try {
      await testPlanDeleteApi(deleting.id)
      toast.success('测试计划已删除')
      setDeleting(null)
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <Page>
      <PageHeader
        title="测试管理 / 计划"
        description="按测试计划组织用例执行：跟踪通过率、已测进度与结果分布，计划内执行记录与用例库快照相互独立。"
        extra={
          <Button icon={Plus} onClick={() => setPlanOpen(true)}>
            新建测试计划
          </Button>
        }
        tabs={
          <Tabs
            bordered={false}
            value={status}
            onChange={(k) => {
              setStatus(k)
              setPage(1)
            }}
            items={STATUS_TABS}
          />
        }
      />

      <Toolbar>
        <SearchInput
          value={keyword}
          onChange={setKeyword}
          placeholder="搜索测试计划名称，回车确认"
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
          className="w-[150px]"
          size="sm"
          value={stage}
          onChange={(v) => setStage(v)}
          options={stageOptions}
          placeholder="全部测试阶段"
        />
        <Select
          className="w-[136px]"
          size="sm"
          value={sort}
          onChange={(v) => setSort(v || 'updatedTime')}
          options={[
            { label: '按更新时间', value: 'updatedTime' },
            { label: '按状态', value: 'status' },
            { label: '按通过率', value: 'passRate' },
          ]}
          clearable={false}
        />
        <span className="ml-auto text-xs text-ink-4">
          {projectName ? (
            <>
              当前项目：<span className="text-ink-2">{projectName}</span> ·{' '}
            </>
          ) : null}
          共 <span className="tabular-nums text-ink-2">{displayTotal}</span> 个计划
        </span>
      </Toolbar>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={displayRows}
          loading={loading}
          rowKey="id"
          onRowClick={(r) => navigate(`/test/plans/${r.id}`)}
          columns={[
            {
              key: 'name',
              title: '计划名称',
              ellipsis: true,
              render: (r) => (
                <Link to={`/test/plans/${r.id}`} className="font-medium text-ink-1 hover:text-brand-500" onClick={(e) => e.stopPropagation()}>
                  {r.name}
                </Link>
              ),
            },
            { key: 'ownerNames', title: '负责人', width: 130, ellipsis: true, render: (r) => <span className="text-ink-3">{r.ownerNames || r.ownerName || '—'}</span> },
            {
              key: 'status',
              title: '状态',
              width: 84,
              render: (r) => (
                <Tag tone={PLAN_STATUS[r.status]?.tone || 'default'} dot>
                  {PLAN_STATUS[r.status]?.label || r.status || '—'}
                </Tag>
              ),
            },
            { key: 'passRate', title: '通过率', width: 80, align: 'right', render: (r) => <span className="tabular-nums text-ink-2">{passRateText(r.passRate)}</span> },
            {
              key: 'executed',
              title: '已测用例',
              width: 132,
              render: (r) => <ExecProgress executed={Number(r.caseExecuted || 0)} total={Number(r.caseTotal || 0)} width={70} />,
            },
            {
              key: 'distribution',
              title: '结果分布',
              width: 170,
              render: (r) => <DistributionBar distribution={r.distribution || {}} width={120} />,
            },
            { key: 'stage', title: '测试阶段', width: 96, render: (r) => <span className="text-ink-3">{stageLabel(r.stage)}</span> },
            {
              key: 'time',
              title: '测试周期',
              width: 168,
              render: (r) =>
                r.startDate || r.endDate ? (
                  <span className="text-xs tabular-nums text-ink-3">
                    {fmtDate(r.startDate) || '—'} ~ {fmtDate(r.endDate) || '—'}
                  </span>
                ) : (
                  <span className="text-xs text-ink-5">未设置</span>
                ),
            },
            {
              key: 'op',
              title: '操作',
              width: 128,
              align: 'center',
              render: (r) => (
                <div className="flex items-center justify-center gap-2.5" onClick={(e) => e.stopPropagation()}>
                  <button type="button" className="text-xs text-brand-500 hover:text-brand-600" onClick={() => navigate(`/test/plans/${r.id}`)}>
                    执行
                  </button>
                  <button
                    type="button"
                    className="text-xs text-ink-3 hover:text-brand-500"
                    onClick={() => navigate(`/test/plans/${r.id}/settings/info`)}
                  >
                    设置
                  </button>
                  <button type="button" className="text-ink-4 hover:text-danger" title="删除" onClick={() => setDeleting(r)}>
                    <Trash2 size={14} />
                  </button>
                </div>
              ),
            },
          ]}
          emptyText="当前条件下还没有测试计划，点右上角「新建测试计划」开始"
          footer={
            !stage ? (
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
            ) : undefined
          }
        />
      </div>

      <PlanFormModal
        open={planOpen}
        onClose={() => setPlanOpen(false)}
        defaultProjectId={projectId}
        onSaved={(id) => {
          if (id) navigate(`/test/plans/${id}`)
          else load()
        }}
      />

      <ConfirmModal
        open={!!deleting}
        onClose={() => setDeleting(null)}
        onConfirm={removePlan}
        title="删除测试计划"
        content={`确定删除测试计划「${deleting?.name || ''}」吗？计划内的执行记录会一并删除，不影响用例库与已生成的测试报告。`}
        danger
        confirmText="删除"
      />
    </Page>
  )
}