import AlertTrendChart from './components/AlertTrendChart'
import AlertDonut from './components/AlertDonut'
import AlertServiceBars from './components/AlertServiceBars'
import AlertHeatmap from './components/AlertHeatmap'
import RecoveryTrendChart from './components/RecoveryTrendChart'
import AlertTimeline from './components/AlertTimeline'

/** 告警总览页签：三行图表布局 + 活动告警时间线 */
export default function AlertOverview({ data, onOpenDetail }) {
  if (!data) return null
  return (
    <div className="flex flex-col gap-3.5">
      <div className="grid grid-cols-1 gap-3.5 xl:grid-cols-[minmax(0,2fr)_minmax(300px,1fr)]">
        <AlertTrendChart points={data.trend24h} activeTotal={data.active?.total ?? 0} />
        <AlertDonut active={data.active} />
      </div>

      <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 xl:grid-cols-3">
        <AlertServiceBars items={data.serviceDistribution} />
        <AlertHeatmap rows={data.heatmap} buckets={data.trend24h} />
        <RecoveryTrendChart recovery={data.recovery7d} />
      </div>

      <AlertTimeline items={data.timeline} generatedAt={data.generatedAt} onOpenDetail={onOpenDetail} />
    </div>
  )
}