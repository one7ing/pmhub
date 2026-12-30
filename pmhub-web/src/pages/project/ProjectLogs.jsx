import { useEffect, useState } from 'react'
import { Avatar, Empty, Loading } from '@/ui'
import { projectLogApi } from '@/api/project'
import { fmtDateTime } from '@/lib/format'

/**
 * 项目详情 →「动态」：按时间倒序展示项目全量操作记录。
 */
export default function ProjectLogs({ projectId }) {
  const [logs, setLogs] = useState([])
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    let alive = true
    setLoading(true)
    projectLogApi({ projectId, pageNum: 1, pageSize: 100 })
      .then((r) => {
        if (alive) setLogs(r?.list || [])
      })
      .catch(() => {
        if (alive) setLogs([])
      })
      .finally(() => {
        if (alive) setLoading(false)
      })
    return () => {
      alive = false
    }
  }, [projectId])

  if (loading && !logs.length) return <Loading />

  return (
    <div>
      <div className="border-b border-line-3 px-1 pb-3">
        <h3 className="text-[14px] font-semibold text-ink-0">项目动态</h3>
        <p className="mt-0.5 text-xs text-ink-4">记录项目创建、成员变动、工作项与文件等关键操作。</p>
      </div>
      {logs.length === 0 ? (
        <Empty compact text="暂无项目动态" />
      ) : (
        <ul className="relative space-y-0 py-2">
          {logs.map((log, idx) => (
            <li key={log.id || idx} className="flex items-start gap-3 px-2 py-2.5 transition-colors hover:bg-surface-hover">
              <Avatar name={log.operator || '系统'} size={26} />
              <div className="min-w-0 flex-1">
                <p className="text-[13px] leading-5 text-ink-1">
                  <span className="font-medium">{log.operator || '系统'}</span>
                  <span className="ml-1.5 text-ink-2">
                    {log.action || '更新了项目'}
                    {log.target ? `：${log.target}` : ''}
                  </span>
                </p>
                <p className="mt-0.5 text-2xs text-ink-4">{fmtDateTime(log.createdAt)}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}