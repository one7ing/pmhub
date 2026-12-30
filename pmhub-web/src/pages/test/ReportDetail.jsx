import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, Pencil } from 'lucide-react'
import { Button, DataTable, DonutChart, Empty, Input, Page, Tag, toast } from '@/ui'
import {
  testReportDetailApi,
  testReportRenameApi,
  testReportExportApi,
  testReportSummaryApi,
} from '@/api/test'
import ExportButton from '@/components/file/ExportButton'
import { RichTextEditor, RichTextView } from './components'
import { PLAN_STATUS, fmtDate, fmtTime, passRateText, useStageOptions, workItemPriorityName, workItemStatusName } from './shared.jsx'

const CHART_COMPONENTS = ['CASE_RESULT_DIST', 'CASE_MODULE_DIST', 'DEFECT_PRIORITY_DIST']

/** 测试报告详情：按模板组件顺序实时聚合渲染 */
export default function ReportDetail() {
  const { reportId } = useParams()
  const navigate = useNavigate()
  const { labelOf: stageLabel } = useStageOptions()

  const [detail, setDetail] = useState(null)
  const [loading, setLoading] = useState(false)
  const [name, setName] = useState('')
  const [editingSummary, setEditingSummary] = useState(false)
  const [summaryDraft, setSummaryDraft] = useState('')
  const [savingSummary, setSavingSummary] = useState(false)

  const load = useCallback(() => {
    if (!reportId) return
    setLoading(true)
    testReportDetailApi(reportId)
      .then((r) => {
        setDetail(r || null)
        setName(r?.report?.name || '')
      })
      .catch(() => setDetail(null))
      .finally(() => setLoading(false))
  }, [reportId])

  useEffect(() => {
    setEditingSummary(false)
    load()
  }, [reportId, load])

  const rename = async () => {
    const next = name.trim()
    const cur = detail?.report?.name || ''
    if (!next) {
      setName(cur)
      return toast.warning('报告名称不能为空')
    }
    if (next === cur) return
    try {
      await testReportRenameApi(reportId, next)
      toast.success('报告名称已更新')
      setDetail((d) => ({ ...d, report: { ...d.report, name: next }, overview: { ...d.overview, reportName: next } }))
    } catch {
      setName(cur)
    }
  }

  const saveSummary = async () => {
    setSavingSummary(true)
    try {
      await testReportSummaryApi(reportId, summaryDraft)
      toast.success('总结已保存')
      setEditingSummary(false)
      load()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSavingSummary(false)
    }
  }

  if (!detail && !loading) {
    return (
      <Page>
        <div className="py-16">
          <Empty text="测试报告不存在或已被删除" />
          <div className="mt-4 flex justify-center">
            <Button variant="default" onClick={() => navigate('/test/reports')}>
              返回报告列表
            </Button>
          </div>
        </div>
      </Page>
    )
  }

  const report = detail?.report || {}
  const template = detail?.template || { components: [] }
  const overview = detail?.overview || {}
  const plans = detail?.plans || []
  const distribution = detail?.distribution || []
  const moduleDistribution = detail?.moduleDistribution || []
  const defectPriority = detail?.defectPriorityDistribution || []
  const defects = detail?.defects || []

  const distText = (list = []) => {
    const parts = list.filter((d) => Number(d.value) > 0).map((d) => `${d.name} ${d.value}`)
    return parts.length ? parts.join(' ') : '—'
  }
  const chartData = (list = []) =>
    list
      .filter((d) => Number(d.value) > 0)
      .map((d) => ({ name: d.name || d.priorityName || '其他', value: Number(d.value) }))
  const sum = (list = []) => list.reduce((s, d) => s + Number(d.value || 0), 0)
  const components = template.components || []
  // 模板里已单独放了「总结」富文本组件时，概览中不再重复展示总结
  const hasSummaryComponent = components.some((c) => c.type === 'RICH_TEXT' && String(c.title || '').trim() === '总结')

  const summaryActions = !editingSummary ? (
    <Button
      size="xs"
      variant="text"
      icon={Pencil}
      onClick={() => {
        setSummaryDraft(overview.summary || '')
        setEditingSummary(true)
      }}
    >
      编辑总结
    </Button>
  ) : (
    <div className="flex items-center gap-2">
      <Button size="xs" variant="default" onClick={() => setEditingSummary(false)}>
        取消
      </Button>
      <Button size="xs" loading={savingSummary} onClick={saveSummary}>
        保存总结
      </Button>
    </div>
  )

  const summaryBody = editingSummary ? (
    <RichTextEditor key={reportId} value={summaryDraft} onChange={setSummaryDraft} placeholder="填写测试结论、风险与后续建议…" minHeight={110} />
  ) : (
    <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
      <RichTextView html={overview.summary} emptyText="暂无总结，点右上角「编辑总结」补充" />
    </div>
  )

  const renderComponent = (comp, index) => {
    const title = comp.title || ''
    const type = comp.type
    if (type === 'OVERVIEW') {
      return (
        <section key={index} className="pm-card overflow-hidden xl:col-span-2">
          <div className="flex items-center justify-between border-b border-line-3 px-5 py-3">
            <h3 className="text-[15px] font-semibold text-ink-0">{title || '概览'}</h3>
            <span className="text-xs text-ink-4">实时聚合 · 创建于 {fmtTime(overview.createdTime)}</span>
          </div>
          <div className="space-y-4 p-5">
            <div className="flex flex-wrap items-center gap-x-6 gap-y-1.5 text-[13px] text-ink-3">
              <span>测试人员：<span className="text-ink-1">{overview.testerName || '—'}</span></span>
              <span>
                开始 / 结束：
                <span className="tabular-nums text-ink-1">
                  {fmtDate(overview.startDate) || '—'} ~ {fmtDate(overview.endDate) || '—'}
                </span>
              </span>
              <span>关联项目：<span className="text-ink-1">{overview.projectName || '—'}</span></span>
              <span>创建人：<span className="text-ink-1">{overview.creatorName || '—'}</span></span>
            </div>

            <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
              <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
                <p className="text-xs text-ink-4">关联测试计划</p>
                <p className="mt-0.5 text-[20px] font-semibold tabular-nums text-ink-0">{overview.planCount ?? plans.length}</p>
              </div>
              <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
                <p className="text-xs text-ink-4">测试用例总数</p>
                <p className="mt-0.5 text-[20px] font-semibold tabular-nums text-ink-0">{overview.total ?? 0}</p>
              </div>
              <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
                <p className="text-xs text-ink-4">已执行用例</p>
                <p className="mt-0.5 text-[20px] font-semibold tabular-nums text-ink-0">{overview.executed ?? 0}</p>
              </div>
              <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
                <p className="text-xs text-ink-4">通过率</p>
                <p className="mt-0.5 text-[20px] font-semibold tabular-nums text-success">{passRateText(overview.passRate)}</p>
              </div>
              <div className="rounded-[8px] border border-line-3 px-3 py-2.5">
                <p className="text-xs text-ink-4">缺陷数</p>
                <p className="mt-0.5 text-[20px] font-semibold tabular-nums text-danger">{overview.defectCount ?? 0}</p>
              </div>
            </div>

            <div>
              <p className="mb-2 text-[13px] font-semibold text-ink-1">执行情况</p>
              {plans.length === 0 ? (
                <p className="rounded-[8px] border border-dashed border-line-2 px-4 py-6 text-center text-xs text-ink-4">报告未关联任何测试计划</p>
              ) : (
                <div className="overflow-x-auto rounded-[8px] border border-line-3">
                  <table className="w-full min-w-[820px] border-collapse text-[13px]">
                    <thead>
                      <tr className="border-b border-line-3 bg-surface-subtle text-left text-xs text-ink-3">
                        <th className="px-3 py-2 font-medium">关联测试计划</th>
                        <th className="px-3 py-2 font-medium">状态</th>
                        <th className="px-3 py-2 font-medium">负责人</th>
                        <th className="px-3 py-2 font-medium">测试阶段</th>
                        <th className="px-3 py-2 text-right font-medium">通过率</th>
                        <th className="px-3 py-2 text-right font-medium">已测用例</th>
                        <th className="px-3 py-2 font-medium">测试用例结果分布</th>
                        <th className="px-3 py-2 text-right font-medium">缺陷数</th>
                        <th className="px-3 py-2 font-medium">缺陷优先级分布</th>
                      </tr>
                    </thead>
                    <tbody>
                      {plans.map((p) => (
                        <tr key={p.planId} className="border-b border-line-3 last:border-b-0">
                          <td className="px-3 py-2.5">
                            <button
                              type="button"
                              className="text-left font-medium text-ink-1 hover:text-brand-500"
                              onClick={() => navigate(`/test/plans/${p.planId}`)}
                            >
                              {p.planName}
                            </button>
                          </td>
                          <td className="px-3 py-2.5">
                            <Tag tone={PLAN_STATUS[p.status]?.tone || 'default'} dot>
                              {PLAN_STATUS[p.status]?.label || p.status}
                            </Tag>
                          </td>
                          <td className="px-3 py-2.5 text-ink-3">{p.ownerNames || '—'}</td>
                          <td className="px-3 py-2.5 text-ink-3">{stageLabel(p.stage)}</td>
                          <td className="px-3 py-2.5 text-right tabular-nums text-ink-1">{passRateText(p.passRate)}</td>
                          <td className="px-3 py-2.5 text-right tabular-nums text-ink-3">
                            {Number(p.caseExecuted || 0)}/{Number(p.caseTotal || 0)}
                          </td>
                          <td className="px-3 py-2.5 text-xs text-ink-3">{distText(p.distribution)}</td>
                          <td className="px-3 py-2.5 text-right tabular-nums text-ink-1">{Number(p.defectCount || 0)}</td>
                          <td className="px-3 py-2.5 text-xs text-ink-3">{distText(p.defectPriorityDistribution)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            {!hasSummaryComponent && (
              <div>
                <div className="mb-2 flex items-center justify-between">
                  <p className="text-[13px] font-semibold text-ink-1">总结</p>
                  {summaryActions}
                </div>
                {summaryBody}
              </div>
            )}
          </div>
        </section>
      )
    }
    if (CHART_COMPONENTS.includes(type)) {
      const list = type === 'CASE_RESULT_DIST' ? distribution : type === 'CASE_MODULE_DIST' ? moduleDistribution : defectPriority
      const data = chartData(list)
      const totalCount = sum(list)
      return (
        <section key={index} className="pm-card overflow-hidden">
          <div className="border-b border-line-3 px-5 py-3">
            <h3 className="text-[15px] font-semibold text-ink-0">{title}</h3>
          </div>
          <div className="p-5">
            <p className="mb-2 text-xs text-ink-4">总共统计 {totalCount} 条数据</p>
            {data.length === 0 ? (
              <div className="flex h-[200px] items-center justify-center text-xs text-ink-4">暂无数据</div>
            ) : (
              <DonutChart data={data} height={200} centerLabel="合计" />
            )}
            {data.length > 0 && (
              <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-ink-3">
                {data.map((d) => (
                  <span key={d.name}>
                    {d.name}：<span className="tabular-nums text-ink-1">{d.value}</span>
                  </span>
                ))}
              </div>
            )}
          </div>
        </section>
      )
    }
    if (type === 'DEFECT_LIST') {
      return (
        <section key={index} className="pm-card overflow-hidden xl:col-span-2">
          <div className="flex items-center justify-between border-b border-line-3 px-5 py-3">
            <h3 className="text-[15px] font-semibold text-ink-0">{title || '关联缺陷列表'}</h3>
            <span className="text-xs text-ink-4">共 {defects.length} 个缺陷</span>
          </div>
          <DataTable
            data={defects}
            rowKey="workItemId"
            columns={[
              { key: 'identifier', title: '编号', width: 96, render: (r) => <span className="tabular-nums text-ink-3">{r.identifier || '—'}</span> },
              { key: 'taskName', title: '缺陷名称', ellipsis: true, render: (r) => <span className="text-ink-1">{r.taskName}</span> },
              {
                key: 'priority',
                title: '优先级',
                width: 86,
                render: (r) => (
                  <Tag tone={Number(r.taskPriority) <= 1 ? 'danger' : Number(r.taskPriority) === 2 ? 'warning' : 'default'}>
                    {r.priorityName || workItemPriorityName(r.taskPriority)}
                  </Tag>
                ),
              },
              { key: 'status', title: '状态', width: 86, render: (r) => <span className="text-ink-3">{r.statusName || workItemStatusName(r.status)}</span> },
              { key: 'planName', title: '所属计划', width: 170, ellipsis: true, render: (r) => <span className="text-ink-3">{r.planName || '—'}</span> },
              { key: 'type', title: '类型', width: 72, render: (r) => <Tag tone="danger">{r.workItemTypeName || '缺陷'}</Tag> },
            ]}
            emptyText="暂无缺陷列表"
          />
        </section>
      )
    }
    if (type === 'RICH_TEXT') {
      const isSummaryTitle = String(title || '').trim() === '总结'
      const content = isSummaryTitle
        ? overview.summary || comp.content || ''
        : comp.content || ''
      return (
        <section key={index} className="pm-card overflow-hidden xl:col-span-2">
          <div className="flex items-center justify-between border-b border-line-3 px-5 py-3">
            <h3 className="text-[15px] font-semibold text-ink-0">{title || '自定义内容'}</h3>
            {isSummaryTitle && summaryActions}
          </div>
          <div className="p-5">
            {isSummaryTitle ? (
              summaryBody
            ) : (
              <RichTextView html={content} emptyText="暂无内容，可在「编辑模板」中维护该组件的富文本内容" />
            )}
          </div>
        </section>
      )
    }
    return null
  }

  return (
    <Page>
      <div className="flex flex-wrap items-center gap-3">
        <button
          type="button"
          className="flex h-8 w-8 items-center justify-center rounded-[8px] text-ink-3 hover:bg-surface-hover hover:text-ink-1"
          title="返回报告列表"
          onClick={() => navigate('/test/reports')}
        >
          <ArrowLeft size={17} />
        </button>
        <span className="shrink-0 text-[13px] text-ink-3">报告名称：</span>
        <Input
          value={name}
          maxLength={200}
          onChange={(e) => setName(e.target.value)}
          onBlur={rename}
          onKeyDown={(e) => {
            if (e.key === 'Enter') e.currentTarget.blur()
          }}
          className="h-9 max-w-[420px] text-[15px] font-semibold"
          placeholder="报告名称"
        />
        {detail?.template?.fallback && <Tag tone="warning">原模板已删除，当前按默认模板渲染</Tag>}
        <div className="ml-auto flex items-center gap-2">
          <Button
            size="sm"
            variant="default"
            icon={Pencil}
            onClick={() => {
              const tid = template.fallback ? 'tpl_default' : template.id || report.templateId || 'tpl_default'
              navigate(`/test/reports/templates/${tid}/edit`)
            }}
          >
            编辑组件
          </Button>
          <ExportButton
            size="sm"
            variant="default"
            action={() => testReportExportApi(reportId)}
            successText="导出任务已创建（Word 文档），完成后可在任务中心下载"
          >
            导出文档
          </ExportButton>
        </div>
      </div>

      <div className="text-xs text-ink-4">
        关联测试计划：{(report.planNames || []).length ? report.planNames.join('、') : '—'} · 模板：{template.name || '默认模板'}
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        {(template.components || []).map((comp, i) => renderComponent(comp, i))}
      </div>

      {(template.components || []).length === 0 && (
        <div className="py-10">
          <Empty text="报告模板暂无组件" description="点右上角「编辑组件」为模板添加展示组件" />
        </div>
      )}
    </Page>
  )
}