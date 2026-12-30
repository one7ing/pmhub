import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast, Toaster, EntityIcon, CircleLabel } from '@/ui'
import { fileCenterDownloadApi, fileCenterPageApi, fileCenterUploadersApi } from '@/api/fileCenter'
import { downloadWithProgress } from '@/lib/download'
import ProgressBar from '@/components/file/ProgressBar'
import { FcFileIcon, FcIcon, FileCenterSprite } from './FileCenterIcons'
import FileCenterDetail from './FileCenterDetail'
import { TYPE_LABELS, TYPE_ICON, formatBytes, formatBytesParts } from './fileCenterUtils'
import './filecenter.css'

const TYPE_TABS = [
  { label: '全部', value: '' },
  { label: '项目文件', value: 'PROJECT' },
  { label: '申报附件', value: 'APPLY' },
  { label: '系统文件', value: 'SYSTEM' },
]

const STATUS_OPTIONS = [
  { label: '全部状态', value: '' },
  { label: '正常', value: 'NORMAL' },
  { label: '文件缺失', value: 'MISSING' },
]

const PAGE_SIZE_OPTIONS = [10, 20, 50]

const EMPTY_FILTERS = {
  keyword: '',
  fileType: '',
  uploaderId: '',
  startDate: '',
  endDate: '',
  status: '',
}

const COLUMNS = [
  { width: '20.4%', title: '文件名' },
  { width: '10.7%', title: '类型' },
  { width: '9.7%', title: '业务归属' },
  { width: '6.8%', title: '版本' },
  { width: '7.8%', title: '上传人' },
  { width: '13.6%', title: '上传时间' },
  { width: '7.8%', title: '大小' },
  { width: '6.8%', title: '状态' },
  { width: '16.4%', title: '操作' },
]

function useOutsideClose(open, onClose) {
  const ref = useRef(null)
  useEffect(() => {
    if (!open) return undefined
    const onDoc = (e) => {
      if (ref.current && !ref.current.contains(e.target)) onClose()
    }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [open, onClose])
  return ref
}

/** 原型同款下拉框：38px 白底圆角，替换原生 Select 以保持 1:1 视觉 */
function FcSelect({ value, options, onChange, style }) {
  const [open, setOpen] = useState(false)
  const ref = useOutsideClose(open, () => setOpen(false))
  const current = options.find((o) => o.value === value) || options[0]
  return (
    <div className="fc-select-wrap" ref={ref} style={style}>
      <button
        type="button"
        className="fc-select-box"
        style={{ width: '100%' }}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <span>{current?.label}</span>
        <FcIcon name="chevron-down" className="fc-icon fc-chev" />
      </button>
      {open && (
        <div className="fc-select-menu" role="listbox">
          {options.map((o) => (
            <button
              key={o.value}
              type="button"
              role="option"
              aria-selected={o.value === value}
              className={`fc-select-option${o.value === value ? ' active' : ''}`}
              onClick={() => {
                onChange(o.value)
                setOpen(false)
              }}
            >
              <span>{o.label}</span>
              {o.value === value && <span>✓</span>}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}

function buildPages(page, totalPages) {
  if (totalPages <= 7) return Array.from({ length: totalPages }, (_, i) => i + 1)
  const pages = [1]
  const start = Math.max(2, page - 1)
  const end = Math.min(totalPages - 1, page + 1)
  if (start > 2) pages.push('l-ellipsis')
  for (let i = start; i <= end; i += 1) pages.push(i)
  if (end < totalPages - 1) pages.push('r-ellipsis')
  pages.push(totalPages)
  return pages
}

function DateBox({ filters, onChange }) {
  return (
    <div className="fc-date-box">
      <FcIcon name="calendar" />
      <label className="fc-date-field">
        <span className={filters.startDate ? 'fc-date-text' : 'fc-date-placeholder'}>
          {filters.startDate || '开始日期'}
        </span>
        <input
          type="date"
          className="fc-date-input"
          aria-label="开始日期"
          value={filters.startDate}
          max={filters.endDate || undefined}
          onChange={(e) => onChange('startDate', e.target.value)}
        />
      </label>
      <span className="fc-dash">—</span>
      <label className="fc-date-field">
        <span className={filters.endDate ? 'fc-date-text' : 'fc-date-placeholder'}>
          {filters.endDate || '结束日期'}
        </span>
        <input
          type="date"
          className="fc-date-input"
          aria-label="结束日期"
          value={filters.endDate}
          min={filters.startDate || undefined}
          onChange={(e) => onChange('endDate', e.target.value)}
        />
      </label>
      <FcIcon name="calendar" />
    </div>
  )
}

export default function FileCenter() {
  const navigate = useNavigate()
  const [filters, setFilters] = useState(EMPTY_FILTERS)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [refreshTick, setRefreshTick] = useState(0)
  const [data, setData] = useState({ list: [], total: 0, stats: {} })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [detail, setDetail] = useState(null)
  const [uploaders, setUploaders] = useState([])
  const [downloadingId, setDownloadingId] = useState('')
  const [downloadState, setDownloadState] = useState({ percent: 0, indeterminate: true })

  useEffect(() => {
    fileCenterUploadersApi()
      .then((res) => setUploaders(Array.isArray(res) ? res : []))
      .catch(() => setUploaders([]))
  }, [refreshTick])

  useEffect(() => {
    let active = true
    setLoading(true)
    setError('')
    const timer = window.setTimeout(async () => {
      try {
        const res = await fileCenterPageApi({
          pageNum: page,
          pageSize,
          keyword: filters.keyword.trim() || undefined,
          fileType: filters.fileType || undefined,
          uploaderId: filters.uploaderId || undefined,
          startDate: filters.startDate || undefined,
          endDate: filters.endDate || undefined,
          status: filters.status || undefined,
        })
        if (!active) return
        setData({
          list: Array.isArray(res?.list) ? res.list : [],
          total: Number(res?.total) || 0,
          stats: res?.stats || {},
        })
      } catch (e) {
        if (active) setError(e?.message || '文件列表加载失败，请稍后重试')
      } finally {
        if (active) setLoading(false)
      }
    }, 220)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [filters, page, pageSize, refreshTick])

  const updateFilter = (key, value) => {
    setPage(1)
    setFilters((prev) => ({ ...prev, [key]: value }))
  }

  const resetFilters = () => {
    setPage(1)
    setFilters(EMPTY_FILTERS)
  }

  const stats = data.stats || {}
  const sizeParts = formatBytesParts(stats.totalSize)
  const statCards = [
    {
      key: 'total',
      label: '文件总数',
      value: Number(stats.totalCount || 0).toLocaleString(),
      icon: 'document',
      entityTone: 'blue',
      onClick: () => updateFilter('fileType', ''),
    },
    {
      key: 'size',
      label: '占用空间',
      value: sizeParts.value,
      unit: sizeParts.unit,
      icon: 'server',
      entityTone: 'blue',
    },
    {
      key: 'PROJECT',
      label: '项目文件',
      value: Number(stats.projectCount || 0).toLocaleString(),
      icon: 'folder',
      entityTone: 'blue',
      onClick: () => updateFilter('fileType', filters.fileType === 'PROJECT' ? '' : 'PROJECT'),
    },
    {
      key: 'APPLY',
      label: '申报附件',
      value: Number(stats.applyCount || 0).toLocaleString(),
      icon: 'mail',
      entityTone: 'blue',
      onClick: () => updateFilter('fileType', filters.fileType === 'APPLY' ? '' : 'APPLY'),
    },
    {
      key: 'SYSTEM',
      label: '系统文件',
      value: Number(stats.systemCount || 0).toLocaleString(),
      icon: 'database',
      entityTone: 'blue',
      onClick: () => updateFilter('fileType', filters.fileType === 'SYSTEM' ? '' : 'SYSTEM'),
    },
  ]

  const uploaderOptions = useMemo(
    () => [
      { label: '全部上传人', value: '' },
      ...uploaders.map((u) => ({ label: u.userName || u.nickName || '未知', value: String(u.userId) })),
    ],
    [uploaders]
  )

  const handleDownload = async (file) => {
    if (!file?.physicalExists) return
    setDownloadingId(file.id)
    setDownloadState({ percent: 0, indeterminate: true })
    let ok = false
    try {
      ok = await downloadWithProgress({
        url: `/system/file-center/download/${encodeURIComponent(file.id)}`,
        filename: file.fileName || '文件',
        onProgress: ({ percent, indeterminate }) =>
          setDownloadState({ percent: percent ?? 0, indeterminate: !!indeterminate }),
      })
      if (ok) toast.success('文件已开始下载')
    } catch {
      /* 下载失败提示由请求层统一处理 */
    } finally {
      setDownloadingId('')
      setDownloadState({ percent: 0, indeterminate: true })
    }
  }

  const canJump = (file) => (file.fileType === 'PROJECT' || file.fileType === 'APPLY') && !!file.bizId

  const goBusiness = (file) => {
    if (!canJump(file)) {
      toast.info('该文件未关联业务页面')
      return
    }
    if (file.fileType === 'PROJECT') navigate(`/projects/${file.bizId}?tab=files`)
    if (file.fileType === 'APPLY') navigate(`/apply/${file.bizId}`)
  }

  const copyPath = async (text) => {
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text)
      } else {
        throw new Error('clipboard unavailable')
      }
      toast.success('路径已复制')
    } catch {
      try {
        const ta = document.createElement('textarea')
        ta.value = text
        ta.style.position = 'fixed'
        ta.style.opacity = '0'
        document.body.appendChild(ta)
        ta.select()
        document.execCommand('copy')
        document.body.removeChild(ta)
        toast.success('路径已复制')
      } catch {
        toast.error('复制失败，请手动复制路径')
      }
    }
  }

  const loadingInitial = loading && data.list.length === 0
  const totalPages = Math.max(1, Math.ceil(data.total / pageSize))
  const pages = buildPages(page, totalPages)
  const hasFilter = useMemo(
    () => Object.entries(filters).some(([k, v]) => (k === 'keyword' ? v.trim() : v)),
    [filters]
  )

  return (
    <div className="fc-page">
      <FileCenterSprite />

      <div className="fc-main">
        <div className="fc-page-head">
          <div>
            <h1 className="fc-page-title">文件管理中心</h1>
            <p className="fc-page-sub">查看系统内所有落盘文件，按类型区分</p>
          </div>
          <button
            type="button"
            className="fc-btn-refresh"
            onClick={() => setRefreshTick((v) => v + 1)}
          >
            <FcIcon name="refresh" className={`fc-icon fc-icon-sm${loading && !loadingInitial ? ' fc-spin' : ''}`} />
            <span>刷新</span>
          </button>
        </div>

        <div className="fc-stats-row fc-stats-five">
          {statCards.map((card) => (
            <div
              key={card.key}
              className={`fc-stat-card${card.onClick ? ' fc-clickable' : ''}`}
              onClick={card.onClick}
              title={card.onClick ? '按此类型筛选' : undefined}
            >
              <EntityIcon icon={card.icon} tone={card.entityTone} size={38} radius={10} />
              <div className="fc-stat-meta">
                <span className="fc-stat-label">{card.label}</span>
                {loading && data.list.length === 0 ? (
                  <span className="fc-stat-skeleton" />
                ) : (
                  <span className="fc-stat-value">
                    {card.value}
                    {card.unit && <span className="unit">{card.unit}</span>}
                  </span>
                )}
              </div>
            </div>
          ))}
        </div>

        <div className="fc-filter-card">
          <div className="fc-search-box">
            <FcIcon name="search" />
            <input
              className="fc-search-input"
              value={filters.keyword}
              onChange={(e) => updateFilter('keyword', e.target.value)}
              placeholder="搜索文件名称"
              aria-label="搜索文件名称"
            />
          </div>

          <div className="fc-seg">
            {TYPE_TABS.map((tab) => (
              <button
                key={tab.value || 'all'}
                type="button"
                className={filters.fileType === tab.value ? 'active' : ''}
                onClick={() => updateFilter('fileType', tab.value)}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <FcSelect
            value={filters.uploaderId}
            options={uploaderOptions}
            onChange={(v) => updateFilter('uploaderId', v)}
          />

          <DateBox filters={filters} onChange={updateFilter} />

          <FcSelect
            value={filters.status}
            options={STATUS_OPTIONS}
            onChange={(v) => updateFilter('status', v)}
          />

          <button type="button" className="fc-btn-reset" onClick={resetFilters}>
            <FcIcon name="refresh" className="fc-icon fc-icon-sm" />
            <span>重置</span>
          </button>
        </div>

        <div className="fc-table-card">
          <div className="fc-table-scroll">
            <table>
              <colgroup>
                {COLUMNS.map((c) => (
                  <col key={c.title} style={{ width: c.width }} />
                ))}
              </colgroup>
              <thead>
                <tr>
                  {COLUMNS.map((c) => (
                    <th key={c.title}>{c.title}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {loadingInitial &&
                  Array.from({ length: 5 }).map((_, i) => (
                    <tr key={`sk-${i}`}>
                      {COLUMNS.map((c, j) => (
                        <td key={c.title}>
                          <span
                            className="fc-skeleton-bar"
                            style={{ width: j === 0 ? '78%' : j === COLUMNS.length - 1 ? '60%' : '48%' }}
                          />
                        </td>
                      ))}
                    </tr>
                  ))}

                {!loadingInitial && error && data.list.length === 0 && (
                  <tr>
                    <td colSpan={COLUMNS.length} className="fc-state-cell">
                      <div className="fc-state-icon">
                        <FcIcon name="doc" />
                      </div>
                      <p className="fc-state-title fc-inline-error">{error}</p>
                      <button
                        type="button"
                        className="fc-state-action"
                        onClick={() => setRefreshTick((v) => v + 1)}
                      >
                        重新加载
                      </button>
                    </td>
                  </tr>
                )}

                {!loadingInitial && !error && data.list.length === 0 && (
                  <tr>
                    <td colSpan={COLUMNS.length} className="fc-state-cell">
                      <div className="fc-state-icon">
                        <FcIcon name="folder" />
                      </div>
                      <p className="fc-state-title">
                        {hasFilter ? '没有找到匹配的文件，可调整筛选条件' : '暂无符合条件的文件'}
                      </p>
                      <p className="fc-state-sub">文件上传后会按类型自动汇总到这里</p>
                      {hasFilter && (
                        <button type="button" className="fc-state-action" onClick={resetFilters}>
                          重置筛选
                        </button>
                      )}
                    </td>
                  </tr>
                )}

                {!loadingInitial &&
                  !error &&
                  data.list.map((file) => {
                    const typeLabel = file.fileTypeName || TYPE_LABELS[file.fileType] || '其他文件'
                    const typeIcon = TYPE_ICON[file.fileType] || 'server'
                    return (
                      <tr key={file.id}>
                        <td>
                          <button
                            type="button"
                            className="fc-file-cell"
                            onClick={() => setDetail(file)}
                            title={file.fileName}
                          >
                            <FcFileIcon file={file} />
                            <span className="fc-fname">{file.fileName || '未命名文件'}</span>
                          </button>
                        </td>
                        <td>
                          <CircleLabel icon={typeIcon}>{typeLabel}</CircleLabel>
                        </td>
                        <td>
                          <span title={file.bizName || ''}>
                            {file.bizName || (file.fileType === 'SYSTEM' ? '系统管理' : '—')}
                          </span>
                        </td>
                        <td>{file.versionNo ? `v${file.versionNo}` : '-'}</td>
                        <td>{file.uploaderName || '—'}</td>
                        <td>{file.createdTime || '—'}</td>
                        <td>{formatBytes(file.sizeBytes)}</td>
                        <td>
                          {file.physicalExists ? (
                            <CircleLabel icon="check">正常</CircleLabel>
                          ) : (
                            <CircleLabel icon="cross">文件缺失</CircleLabel>
                          )}
                        </td>
                        <td>
                          <div className="fc-ops">
                            <button type="button" className="fc-link-btn" onClick={() => setDetail(file)}>
                              详情
                            </button>
                            <button
                              type="button"
                              className="fc-link-btn"
                              disabled={!file.physicalExists || downloadingId === file.id}
                              onClick={() => handleDownload(file)}
                            >
                              {downloadingId === file.id ? '下载中' : '下载'}
                            </button>
                            {downloadingId === file.id && (
                              <ProgressBar
                                percent={downloadState.percent}
                                indeterminate={downloadState.indeterminate}
                                size="sm"
                                className="w-[86px]"
                                showLabel
                              />
                            )}
                            <button type="button" className="fc-link-btn" onClick={() => goBusiness(file)}>
                              前往业务页面
                            </button>
                          </div>
                        </td>
                      </tr>
                    )
                  })}
              </tbody>
            </table>
          </div>

          <div className="fc-table-footer">
            <span>共 {data.total} 条</span>
            <span className="fc-page-size">
              <select
                value={pageSize}
                aria-label="每页条数"
                onChange={(e) => {
                  setPageSize(Number(e.target.value))
                  setPage(1)
                }}
              >
                {PAGE_SIZE_OPTIONS.map((n) => (
                  <option key={n} value={n}>每页 {n} 条</option>
                ))}
              </select>
              <FcIcon name="chevron-down" />
            </span>
            <button
              type="button"
              className="fc-page-btn bordered"
              disabled={page <= 1}
              onClick={() => setPage((p) => Math.max(1, p - 1))}
            >
              ‹&nbsp;上一页
            </button>
            <div className="fc-pager">
              {pages.map((p) =>
                typeof p === 'number' ? (
                  <button
                    key={p}
                    type="button"
                    className={`fc-page-btn${p === page ? ' active' : ''}`}
                    onClick={() => setPage(p)}
                  >
                    {p}
                  </button>
                ) : (
                  <span key={p} className="fc-page-btn" aria-hidden="true">…</span>
                )
              )}
            </div>
            <button
              type="button"
              className="fc-page-btn bordered"
              disabled={page >= totalPages}
              onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
            >
              下一页&nbsp;›
            </button>
          </div>
        </div>
      </div>

      <FileCenterDetail
        detail={detail}
        downloading={!!detail && downloadingId === detail.id}
        onClose={() => setDetail(null)}
        onDownload={handleDownload}
        onJump={(file) => {
          setDetail(null)
          goBusiness(file)
        }}
        onCopy={copyPath}
        canJump={canJump}
      />

      <Toaster />
    </div>
  )
}