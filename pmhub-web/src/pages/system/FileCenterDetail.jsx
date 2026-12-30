import { useEffect } from 'react'
import { CircleLabel } from '@/ui'
import { FcFileIcon, FcIcon, extOf } from './FileCenterIcons'
import { BIZ_TYPE_LABELS, TYPE_LABELS, TYPE_ICON, formatBytes } from './fileCenterUtils'

function Field({ label, value, status }) {
  if (status) {
    return (
      <div className="fc-d-field">
        <span className="k">{label}</span>
        <span className="v status">
          <CircleLabel icon={status === 'missing' ? 'cross' : 'check'} size={13}>
            {status === 'missing' ? '文件缺失' : '正常'}
          </CircleLabel>
        </span>
      </div>
    )
  }
  return (
    <div className="fc-d-field">
      <span className="k">{label}</span>
      <span className="v" title={typeof value === 'string' ? value : undefined}>{value ?? '—'}</span>
    </div>
  )
}

/**
 * 文件详情抽屉：1:1 复刻原型（文件头卡 + 基本信息 + 存储信息 + 业务归属 + 底部操作）
 * @param {object} props
 * @param {object|null} props.detail 当前文件
 * @param {boolean} props.downloading 是否下载中
 * @param {() => void} props.onClose 关闭
 * @param {(file: object) => void} props.onDownload 下载
 * @param {(file: object) => void} props.onJump 前往业务页面
 * @param {(path: string) => void} props.onCopy 复制路径
 * @param {(file: object) => boolean} props.canJump 是否可跳转业务
 */
export default function FileCenterDetail({ detail, downloading, onClose, onDownload, onJump, onCopy, canJump }) {
  useEffect(() => {
    if (!detail) return undefined
    const onKey = (e) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [detail, onClose])

  if (!detail) return null

  const ext = extOf(detail)
  const typeLabel = detail.fileTypeName || TYPE_LABELS[detail.fileType] || '其他文件'
  const version = detail.versionNo ? `v${detail.versionNo}` : ''
  const exists = !!detail.physicalExists
  const storageKey = detail.storageKey || '—'
  const bizTypeLabel = BIZ_TYPE_LABELS[detail.fileType] || '系统管理'
  const bizName = detail.bizName || (detail.fileType === 'SYSTEM' ? '系统通用文件' : '—')

  return (
    <>
      <div className="fc-d-mask" onClick={onClose} />
      <aside className="fc-d-drawer" role="dialog" aria-modal="true" aria-label="文件详情">
        <div className="fc-d-drawer-head">
          <span className="fc-d-drawer-title">文件详情</span>
          <button type="button" className="fc-d-close" onClick={onClose} aria-label="关闭">
            <FcIcon name="x" />
          </button>
        </div>

        <div className="fc-d-drawer-body">
          <div className="fc-d-file-hero">
            <div className="fc-d-hero-icon">
              <FcFileIcon file={detail} />
            </div>
            <div className="fc-d-hero-info">
              <div className="fc-d-hero-name" title={detail.fileName}>
                {detail.fileName || '未命名文件'}
              </div>
              <div className="fc-d-hero-meta">
                {ext ? ext.toUpperCase() : '文件'} • {formatBytes(detail.sizeBytes)}
              </div>
              <div className="fc-d-hero-tags">
                <CircleLabel icon={TYPE_ICON[detail.fileType] || 'server'} size={14}>
                  {typeLabel}
                </CircleLabel>
                {version && <span className="fc-d-mini-tag">{version}</span>}
                <CircleLabel icon={exists ? 'check' : 'cross'} size={14}>
                  {exists ? '正常' : '文件缺失'}
                </CircleLabel>
              </div>
            </div>
          </div>

          <div className="fc-d-section">
            <div className="fc-d-sec-title">
              <span className="fc-d-sec-ic"><FcIcon name="doc-fill" /></span>
              <span>基本信息</span>
            </div>
            <div className="fc-d-info-grid">
              <Field label="文件名" value={detail.fileName || '—'} />
              <Field label="文件类型" value={typeLabel} />
              <Field label="文件大小" value={formatBytes(detail.sizeBytes)} />
              <Field label="文件格式" value={ext ? ext.toUpperCase() : '—'} />
              <Field label="版本号" value={version || '—'} />
              <Field label="上传人" value={detail.uploaderName || '—'} />
              <Field label="上传时间" value={detail.createdTime || '—'} />
              <Field label="存储状态" status={exists ? 'ok' : 'missing'} />
            </div>
          </div>

          <div className="fc-d-section">
            <div className="fc-d-sec-title">
              <span className="fc-d-sec-ic"><FcIcon name="server" /></span>
              <span>存储信息</span>
            </div>
            <div className="fc-d-storage-row">
              <span className="k">相对存储路径</span>
              <div className="fc-path" title={storageKey}>
                <span>{storageKey}</span>
              </div>
              <button
                type="button"
                className="fc-d-copy"
                aria-label="复制路径"
                title="复制路径"
                onClick={() => onCopy(storageKey)}
              >
                <FcIcon name="copy" className="fc-icon fc-icon-sm" />
              </button>
            </div>
          </div>

          <div className="fc-d-section" style={{ marginBottom: 2 }}>
            <div className="fc-d-sec-title">
              <span className="fc-d-sec-ic"><FcIcon name="layers" /></span>
              <span>业务归属</span>
            </div>
            <div className="fc-d-biz-row">
              <span className="k">业务类型</span>
              <span className="v">{bizTypeLabel}</span>
            </div>
            <div className="fc-d-biz-row">
              <span className="k">业务名称</span>
              <span className="v" title={bizName}>{bizName}</span>
            </div>
            {canJump(detail) && (
              <button type="button" className="fc-d-jump" onClick={() => onJump(detail)}>
                <FcIcon name="arrow-right" />
                <span>前往业务页面</span>
              </button>
            )}
          </div>
        </div>

        <div className="fc-d-drawer-foot">
          <button type="button" className="fc-d-foot-close" onClick={onClose}>
            <span style={{ display: 'inline-flex' }}><FcIcon name="x" className="fc-icon fc-icon-sm" /></span>
            <span>关闭</span>
          </button>
          <button
            type="button"
            className="fc-d-foot-download"
            disabled={!exists || downloading}
            onClick={() => onDownload(detail)}
          >
            <span style={{ display: 'inline-flex' }}><FcIcon name="download" className="fc-icon fc-icon-sm" /></span>
            <span>{downloading ? '下载中' : '下载'}</span>
          </button>
        </div>
      </aside>
    </>
  )
}