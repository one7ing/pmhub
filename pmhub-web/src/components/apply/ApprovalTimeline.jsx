import { useMemo, useState } from 'react'
import { Check, X, Clock, ChevronDown, ChevronRight } from 'lucide-react'
import { Avatar } from '@/ui'
import { cn } from '@/lib/cn'

const MULTI_MODE_TEXT = { 1: '会签', 2: '或签', 3: '依次' }

// 快照行状态：0 待处理 / 1 已通过 / 2 已驳回 / 3 已取消 / 5 等待中 / 6 未开始
const ROW_STATUS_TEXT = { 0: '待审批', 1: '已同意', 2: '已驳回', 3: '已取消', 5: '等待中', 6: '未开始' }

// 节点整体状态由后端按同轮同节点多行推导，前端只做展示映射
const NODE_STATUS_MAP = {
  PASSED: { state: 'done', text: '已通过' },
  REJECTED: { state: 'reject', text: '已驳回' },
  CANCELED: { state: 'canceled', text: '已取消' },
  NOT_STARTED: { state: 'notStarted', text: '未开始' },
  PROCESSING: { state: 'wait', text: '审批中' },
}

const toNodeState = (group) => {
  const byStatus = NODE_STATUS_MAP[group.nodeStatus]
  if (byStatus) return byStatus
  // 兼容未返回 nodeStatus 的历史数据
  if (group.records.some((r) => r?.status === 2 || r?.result === 2)) return { state: 'reject', text: '已驳回' }
  if (group.records.some((r) => r?.status === 1 || r?.result === 1)) return { state: 'done', text: '已通过' }
  if (group.records.length && group.records.every((r) => (r?.status ?? r?.result) === 3)) {
    return { state: 'canceled', text: '已取消' }
  }
  return { state: 'wait', text: '处理中' }
}

/** 后端时间 "2026-11-24 20:10:00" → "11/24 20:10" */
const shortTime = (value) => {
  if (!value) return ''
  const m = String(value).match(/\d{4}-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/)
  return m ? `${m[1]}/${m[2]} ${m[3]}:${m[4]}` : String(value)
}

/** 左侧轨道节点图标：实心蓝勾 / 红叉 / 灰色取消 / 等待圆环 */
function RailIcon({ state, active }) {
  if (state === 'done') {
    return (
      <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-500">
        <Check size={14} strokeWidth={3} className="text-white" />
      </span>
    )
  }
  if (state === 'reject') {
    return (
      <span className="flex h-6 w-6 items-center justify-center rounded-full bg-danger">
        <X size={14} strokeWidth={3} className="text-white" />
      </span>
    )
  }
  if (state === 'canceled') {
    return (
      <span className="flex h-6 w-6 items-center justify-center rounded-full border-2 border-line-2 bg-surface-hover text-ink-4">
        <X size={12} strokeWidth={2.5} />
      </span>
    )
  }
  return (
    <span
      className={cn(
        'flex h-6 w-6 items-center justify-center rounded-full border-2 bg-surface-card',
        active ? 'border-brand-500 text-brand-500' : 'border-line-2 text-ink-5'
      )}
    >
      <Clock size={12} strokeWidth={2.5} />
    </span>
  )
}

/** 单个审批人：系统默认圆形姓氏头像 + 姓名，右侧状态与时间；有意见时展示在下方 */
function ApproverRow({ rec }) {
  const status = rec.status ?? rec.result
  const ok = status === 1
  const reject = status === 2
  const decided = ok || reject
  const action = rec.statusLabel || ROW_STATUS_TEXT[status] || '待审批'
  const showOrder = rec.multiMode === 3 && rec.approverOrder
  const displayName = `${rec.operator || rec.approverName || '?'}${showOrder ? `（第 ${rec.approverOrder} 位）` : ''}`
  return (
    <div className="py-1">
      <div className="flex items-center gap-2.5">
        <Avatar name={rec.operator || rec.approverName || '?'} size={24} />
        <span className="truncate text-[14px] text-ink-1">{displayName}</span>
        <span className="ml-auto shrink-0 whitespace-nowrap text-[13px] text-ink-4">
          {decided && rec.time ? `${action} · ${shortTime(rec.time)}` : action}
        </span>
      </div>
      {rec.comment && (
        <p className="ml-[34px] mt-1.5 rounded-md bg-surface-subtle px-2.5 py-1.5 text-xs leading-5 text-ink-3">
          {rec.comment}
        </p>
      )}
    </div>
  )
}

/** 尚未指派/无操作记录的等待行：与系统头像同尺寸的圆形占位 */
function PendingRow({ text = '等待审批人处理' }) {
  return (
    <div className="flex items-center gap-2.5 py-1">
      <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-surface-hover text-ink-4">
        <Clock size={13} />
      </span>
      <span className="truncate text-[14px] text-ink-4">{text}</span>
      <span className="ml-auto shrink-0 whitespace-nowrap text-[13px] text-ink-5">待处理</span>
    </div>
  )
}

function groupTimeline(timeline = []) {
  const ordered = [...timeline].sort(
    (a, b) =>
      (a.round || 1) - (b.round || 1) ||
      (a.seq || 0) - (b.seq || 0) ||
      (a.approverOrder || 0) - (b.approverOrder || 0)
  )
  const groups = []
  const map = new Map()
  for (const t of ordered) {
    const key = `${t.round || 1}-${t.seq || 0}-${t.nodeCode || t.nodeName || 'NODE'}`
    if (!map.has(key)) {
      const group = {
        key,
        name: t.nodeName || '审批节点',
        seq: t.seq || 0,
        round: t.round || 1,
        nodeCode: t.nodeCode,
        multiMode: t.multiMode ?? null,
        nodeStatus: t.nodeStatus || null,
        records: [],
      }
      map.set(key, group)
      groups.push(group)
    }
    map.get(key).records.push(t)
  }
  return groups
}

/**
 * 审批流程时间线：按轮次折叠历史轮次，当前轮展开；同节点多人按会签/或签/依次展示状态、顺序与意见。
 */
export default function ApprovalTimeline({ timeline = [] }) {
  const groups = useMemo(() => groupTimeline(timeline), [timeline])
  // 默认只展开最新一轮，历史驳回轮次折叠起来避免页面过长
  const [expanded, setExpanded] = useState(() => new Set())
  if (!groups.length) {
    return <div className="py-6 text-center text-xs text-ink-3">暂无审批记录，提交后会按流程生成</div>
  }

  const rounds = [...new Set(groups.map((g) => g.round))].sort((a, b) => a - b)
  const latestRound = rounds[rounds.length - 1]
  const hasMultipleRounds = rounds.length > 1

  const toggleRound = (round) => {
    setExpanded((prev) => {
      const next = new Set(prev)
      if (next.has(round)) next.delete(round)
      else next.add(round)
      return next
    })
  }

  const renderGroup = (g, gi, roundGroups, isCurrentRound) => {
    const { state, text: stateText } = toNodeState(g)
    // 当前轮第一个处理中节点高亮
    const firstWaiting = isCurrentRound
      ? roundGroups.findIndex((item) => toNodeState(item).state === 'wait')
      : -1
    const active = state === 'wait' && gi === firstWaiting
    const modeText = g.multiMode ? MULTI_MODE_TEXT[g.multiMode] : ''
    return (
      <div key={g.key} className="relative flex gap-3.5 pb-5 last:pb-0">
        {gi < roundGroups.length - 1 && <span className="absolute bottom-1 left-[11px] top-7 w-px bg-line-2" />}
        <div className="relative z-10 mt-0.5">
          <RailIcon state={state} active={active} />
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-baseline gap-1">
            <h4 className="text-[15px] font-semibold text-ink-1">
              {hasMultipleRounds ? `第${g.round}轮 · ` : ''}
              {g.name}
            </h4>
            {modeText && g.records.length > 1 && (
              <span className="rounded bg-surface-hover px-1.5 py-0.5 text-2xs text-ink-3">{modeText}</span>
            )}
            <span
              className={cn(
                'text-[15px] font-semibold',
                state === 'reject'
                  ? 'text-danger'
                  : state === 'wait' || state === 'notStarted' || state === 'canceled'
                    ? 'text-ink-3'
                    : 'text-ink-1'
              )}
            >
              · {stateText}
            </span>
          </div>
          <div className="mt-1">
            {g.records.map((r, ri) =>
              r.operator || r.approverName ? (
                <ApproverRow key={r.id || `${r.approverId || ri}-${ri}`} rec={r} />
              ) : (
                <PendingRow key={ri} />
              )
            )}
          </div>
        </div>
      </div>
    )
  }

  return (
    <div>
      {rounds.map((round) => {
        const roundGroups = groups.filter((g) => g.round === round)
        const isCurrent = round === latestRound
        // 当前轮默认展开；历史轮次按用户点击展开
        const open = isCurrent || expanded.has(round)
        const roundState = roundGroups.some((g) => toNodeState(g).state === 'reject')
          ? '驳回'
          : roundGroups.some((g) => toNodeState(g).state === 'wait')
            ? '审批中'
            : roundGroups.every((g) => toNodeState(g).state === 'canceled')
              ? '已取消'
              : '已结束'
        return (
          <div key={round}>
            {hasMultipleRounds && (
              <button
                type="button"
                onClick={() => toggleRound(round)}
                className="mb-2 flex w-full items-center gap-1.5 rounded-md bg-surface-subtle px-2.5 py-1.5 text-left text-xs text-ink-3 hover:bg-surface-hover"
              >
                {open ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                <span className="font-medium text-ink-2">第 {round} 轮</span>
                <span>· {roundState}</span>
                {!isCurrent && <span className="ml-auto text-ink-4">{open ? '收起' : '展开查看历史'}</span>}
              </button>
            )}
            {open && (
              <div className={cn(hasMultipleRounds && !isCurrent && 'pb-3', hasMultipleRounds && round !== rounds[0] && 'mt-2')}>
                {roundGroups.map((g, gi) => renderGroup(g, gi, roundGroups, isCurrent))}
              </div>
            )}
          </div>
        )
      })}
    </div>
  )
}