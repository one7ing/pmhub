import { useCallback, useEffect, useMemo, useState } from 'react'
import { Plus, RefreshCw, Trash2 } from 'lucide-react'
import {
  Button,
  ConfirmModal,
  DataTable,
  Input,
  Modal,
  Pagination,
  Progress,
  Select,
  Tag,
  Textarea,
  ToolButton,
  toast,
} from '@/ui'
import {
  expenseAddApi,
  expenseDeleteApi,
  expenseItemsApi,
  expensePageApi,
  expenseSummaryApi,
} from '@/api/project'
import { fmtDate, fmtMoney } from '@/lib/format'

const fmtRate = (v) => (v === null || v === undefined ? '—' : `${Number(v).toFixed(1)}%`)
const today = () => fmtDate(new Date())

const EMPTY_FORM = { itemCode: null, amount: '', expenseDate: today(), remark: '' }

/**
 * 项目详情 →「预算」页签：单项目预算概况、分科目执行、支出明细、登记支出 / 删除支出。
 * 全局「预算经费」页只做汇总，单项目能力集中在这里。
 */
export default function ProjectBudgetPanel({ projectId, refreshKey = 0 }) {
  const [summary, setSummary] = useState(null)
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [tick, setTick] = useState(0)

  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [itemCode, setItemCode] = useState(null)
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [listLoading, setListLoading] = useState(true)

  const [modalOpen, setModalOpen] = useState(false)
  const [form, setForm] = useState(EMPTY_FORM)
  const [submitting, setSubmitting] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(null)

  const reload = useCallback(() => setTick((t) => t + 1), [])

  useEffect(() => {
    let alive = true
    expenseItemsApi()
      .then((res) => {
        if (!alive) return
        const list = Array.isArray(res) ? res : res?.list || res?.data || []
        setItems(list)
      })
      .catch(() => {
        if (alive) setItems([])
      })
    return () => {
      alive = false
    }
  }, [])

  useEffect(() => {
    if (!projectId) return undefined
    let alive = true
    setLoading(true)
    expenseSummaryApi(projectId)
      .then((res) => {
        if (alive) setSummary(res || null)
      })
      .catch(() => {
        if (alive) setSummary(null)
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [projectId, refreshKey, tick])

  useEffect(() => {
    if (!projectId) return undefined
    let alive = true
    setListLoading(true)
    expensePageApi({ projectId, pageNum: page, pageSize, itemCode: itemCode || undefined })
      .then((res) => {
        if (!alive) return
        setRows(res?.list || [])
        setTotal(Number(res?.total) || 0)
      })
      .catch(() => {
        if (!alive) return
        setRows([])
        setTotal(0)
      })
      .finally(() => {
        if (alive) setListLoading(false)
      })
    return () => {
      alive = false
    }
  }, [projectId, page, pageSize, itemCode, refreshKey, tick])

  const itemOptions = useMemo(
    () =>
      items.map((it) => ({
        label: it.label || it.itemName || it.name || it.code || it.value,
        value: it.code || it.value,
      })),
    [items]
  )

  const canAdd = !!summary?.canAdd
  const budget = Number(summary?.budget) || 0
  const spent = Number(summary?.spent) || 0
  const remain = summary ? Number(summary.remain ?? budget - spent) : 0
  const rate = summary?.rate ?? summary?.executeRate
  const over = !!summary?.overBudget || (budget > 0 && spent > budget)
  const canAddReason =
    summary && !canAdd ? '项目已结项或已终止，或当前账号无登记权限，无法登记支出' : ''

  const openAdd = () => {
    if (!canAdd) {
      toast.warning(canAddReason || '当前不可登记支出')
      return
    }
    setForm({ ...EMPTY_FORM, expenseDate: today() })
    setModalOpen(true)
  }

  const submitAdd = async () => {
    const amount = Number(form.amount)
    if (!form.itemCode) return toast.warning('请选择支出科目')
    if (form.amount === '' || Number.isNaN(amount) || amount <= 0) return toast.warning('请输入大于 0 的支出金额')
    if (!form.expenseDate) return toast.warning('请选择支出日期')
    setSubmitting(true)
    try {
      await expenseAddApi({
        projectId,
        itemCode: form.itemCode,
        amount,
        expenseDate: form.expenseDate,
        remark: form.remark?.trim() || undefined,
      })
      toast.success('支出已登记')
      setModalOpen(false)
      setPage(1)
      reload()
    } catch {
      /* 请求层已提示 */
    } finally {
      setSubmitting(false)
    }
  }

  const confirmDeleteExpense = async () => {
    const id = confirmDelete?.id
    if (!id) return
    try {
      await expenseDeleteApi(id)
      toast.success('支出记录已删除')
      setConfirmDelete(null)
      reload()
    } catch {
      /* 请求层已提示 */
    }
  }

  const columns = useMemo(
    () => [
      { key: 'itemName', title: '支出科目', width: 130, render: (r) => <span className="text-xs text-ink-1">{r.itemName || itemOptions.find((i) => i.value === r.itemCode)?.label || r.itemCode || '—'}</span> },
      { key: 'amount', title: '金额', width: 120, align: 'right', render: (r) => <span className="text-xs font-medium tabular-nums text-ink-0">{fmtMoney(r.amount)}</span> },
      { key: 'expenseDate', title: '支出日期', width: 108, render: (r) => <span className="text-xs tabular-nums text-ink-2">{fmtDate(r.expenseDate)}</span> },
      { key: 'handlerName', title: '经办人', width: 96, render: (r) => <span className="text-xs text-ink-2">{r.handlerName || '—'}</span> },
      { key: 'remark', title: '备注', width: 200, ellipsis: true, render: (r) => <span className="block truncate text-xs text-ink-2" title={r.remark}>{r.remark || '—'}</span> },
      { key: 'createdTime', title: '登记时间', width: 130, render: (r) => <span className="text-xs tabular-nums text-ink-3">{fmtDate(r.createdTime, 'YYYY-MM-DD HH:mm')}</span> },
      {
        key: 'op',
        title: '',
        width: 56,
        align: 'right',
        render: (r) => (
          <ToolButton
            title="删除支出"
            className="text-ink-4 hover:border-danger-border hover:bg-danger-bg hover:text-danger-fg"
            onClick={(e) => {
              e.stopPropagation()
              setConfirmDelete({ id: r.id, amount: r.amount, itemName: r.itemName })
            }}
          >
            <Trash2 size={13} />
          </ToolButton>
        ),
      },
    ],
    [itemOptions]
  )

  if (loading && !summary) {
    return (
      <div className="space-y-4">
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="h-20 animate-pulse rounded-[8px] bg-surface-subtle" />
          ))}
        </div>
        <div className="h-56 animate-pulse rounded-[8px] bg-surface-subtle" />
      </div>
    )
  }

  return (
    <div className="space-y-4">
      {/* 概况 KPI */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <SummaryCard label="预算总额" value={summary ? fmtMoney(budget) : '—'} />
        <SummaryCard label="已支出" value={summary ? fmtMoney(spent) : '—'} tone={over ? 'text-danger' : ''} />
        <SummaryCard label="剩余" value={summary ? fmtMoney(remain) : '—'} tone={remain < 0 ? 'text-danger' : ''} />
        <SummaryCard
          label="执行率"
          value={budget > 0 ? fmtRate(rate) : '—'}
          extra={over ? <Tag tone="danger">已超支</Tag> : null}
          tone={over ? 'text-danger' : ''}
        />
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-[minmax(0,340px)_minmax(0,1fr)]">
        {/* 分科目执行 */}
        <section className="rounded-[8px] border border-line-3 bg-surface-card p-4">
          <div className="flex items-center justify-between">
            <h3 className="text-[13px] font-semibold text-ink-0">分科目执行</h3>
            <ToolButton title="刷新预算" onClick={reload}>
              <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
            </ToolButton>
          </div>
          <div className="mt-3 space-y-3">
            {(summary?.items || []).length === 0 && (
              <p className="py-6 text-center text-xs text-ink-4">暂无分科目支出数据</p>
            )}
            {(summary?.items || []).map((it) => {
              const ratio = Math.min(100, Math.max(0, Number(it.ratio) || 0))
              return (
                <div key={it.itemCode || it.itemName}>
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-ink-2">{it.itemName || it.itemCode}</span>
                    <span className="tabular-nums text-ink-1">
                      {fmtMoney(it.spent)}
                      <span className="ml-1 text-ink-4">{Number(it.spent) > 0 ? `${ratio.toFixed(1)}%` : ''}</span>
                    </span>
                  </div>
                  <Progress value={ratio} size="sm" tone="primary" className="mt-1.5" />
                </div>
              )
            })}
          </div>
        </section>

        {/* 支出明细 */}
        <section className="overflow-hidden rounded-[8px] border border-line-3 bg-surface-card">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line-3 px-4 py-2.5">
            <h3 className="text-[13px] font-semibold text-ink-0">支出明细</h3>
            <div className="flex flex-wrap items-center gap-2">
              <Select
                className="w-[132px]"
                size="sm"
                value={itemCode}
                onChange={(v) => {
                  setItemCode(v || null)
                  setPage(1)
                }}
                options={itemOptions}
                placeholder="全部支出科目"
              />
              <Button
                variant={canAdd ? 'primary' : 'default'}
                size="sm"
                icon={Plus}
                onClick={openAdd}
                title={canAdd ? '登记支出' : canAddReason}
                className={canAdd ? '' : 'cursor-not-allowed opacity-60'}
              >
                登记支出
              </Button>
            </div>
          </div>
          {!canAdd && summary && (
            <div className="border-b border-line-3 bg-[#fbfcfe] px-4 py-2 text-2xs text-ink-3">
              {canAddReason || '当前不可登记支出：项目已结项 / 已终止，或当前账号无登记权限。'}
            </div>
          )}
          <DataTable
            columns={columns}
            data={rows}
            loading={listLoading}
            rowKey="id"
            minWidth={720}
            emptyText={itemCode ? '该科目下暂无支出记录' : '还没有登记任何支出'}
            empty={
              listLoading ? undefined : (
                <div className="flex flex-col items-center gap-2 py-10 text-center">
                  <p className="text-sm text-ink-2">{itemCode ? '该科目下暂无支出记录' : '还没有登记任何支出'}</p>
                  <p className="text-xs text-ink-4">{canAdd ? '点击右上角「登记支出」添加第一条记录' : '当前项目不可新增支出记录'}</p>
                </div>
              )
            }
            footer={
              total > 0 ? (
                <div className="px-4">
                  <Pagination
                    total={total}
                    page={page}
                    pageSize={pageSize}
                    onChange={setPage}
                    onPageSizeChange={(size) => {
                      setPageSize(size)
                      setPage(1)
                    }}
                    className="!py-2.5"
                  />
                </div>
              ) : null
            }
          />
        </section>
      </div>

      <Modal
        open={modalOpen}
        onClose={() => (submitting ? null : setModalOpen(false))}
        title="登记支出"
        footer={
          <>
            <Button variant="default" onClick={() => setModalOpen(false)} disabled={submitting}>
              取消
            </Button>
            <Button variant="primary" loading={submitting} onClick={submitAdd}>
              确认登记
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-medium text-ink-2">
              支出科目 <span className="text-danger">*</span>
            </label>
            <Select
              value={form.itemCode}
              onChange={(v) => setForm((f) => ({ ...f, itemCode: v }))}
              options={itemOptions}
              placeholder="请选择支出科目"
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="mb-1.5 block text-xs font-medium text-ink-2">
                支出金额（元） <span className="text-danger">*</span>
              </label>
              <Input
                type="number"
                min="0"
                step="0.01"
                value={form.amount}
                onChange={(e) => setForm((f) => ({ ...f, amount: e.target.value }))}
                placeholder="如 1200.00"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-medium text-ink-2">
                支出日期 <span className="text-danger">*</span>
              </label>
              <Input
                type="date"
                value={form.expenseDate}
                onChange={(e) => setForm((f) => ({ ...f, expenseDate: e.target.value }))}
              />
            </div>
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-medium text-ink-2">备注</label>
            <Textarea
              rows={3}
              value={form.remark}
              onChange={(e) => setForm((f) => ({ ...f, remark: e.target.value }))}
              placeholder="选填：用途说明、票据号等"
            />
          </div>
          {budget > 0 && form.amount && Number(form.amount) + spent > budget && (
            <p className="rounded-[6px] border border-warning-border bg-warning-bg px-3 py-2 text-xs text-warning-fg">
              本次登记后累计支出 {fmtMoney(spent + Number(form.amount))} 将超过预算 {fmtMoney(budget)}，请确认金额是否准确。
            </p>
          )}
        </div>
      </Modal>

      <ConfirmModal
        open={!!confirmDelete}
        onClose={() => setConfirmDelete(null)}
        title="删除支出记录"
        content={
          confirmDelete
            ? `确定删除「${confirmDelete.itemName || '支出'}」${fmtMoney(confirmDelete.amount)} 这条支出记录吗？删除后预算与执行率将重新计算。`
            : ''
        }
        danger
        confirmText="确认删除"
        onConfirm={confirmDeleteExpense}
      />
    </div>
  )
}

function SummaryCard({ label, value, extra, tone = '' }) {
  return (
    <div className="rounded-[8px] border border-line-3 bg-surface-card px-4 py-3">
      <div className="flex items-center justify-between gap-2">
        <span className="text-2xs text-ink-3">{label}</span>
        {extra}
      </div>
      <div className={`mt-1.5 text-[20px] font-semibold leading-7 tabular-nums ${tone || 'text-ink-0'}`}>{value}</div>
    </div>
  )
}