import { Download, Pencil, Trash2, History } from 'lucide-react'
import { Avatar, Button, DataTable, Empty, Pagination, SearchInput, Select, Tag } from '@/ui'
import { fmtDateTime, fileSize } from '@/lib/format'
import { PROJECT_FILE_CATEGORIES } from '@/lib/fileRules'
import ProgressBar from '@/components/file/ProgressBar'

const FILE_CATEGORY_META = {
  doc: { label: '文档', tone: 'bg-brand-50 text-brand-600', exts: ['doc', 'docx', 'pdf', 'txt', 'md'] },
  sheet: { label: '表格', tone: 'bg-success-bg text-success-fg', exts: ['xls', 'xlsx', 'csv'] },
  slide: { label: '演示', tone: 'bg-warning-bg text-warning-fg', exts: ['ppt', 'pptx'] },
  image: { label: '图片', tone: 'bg-purple-bg text-purple-fg', exts: ['png', 'jpg', 'jpeg', 'gif', 'webp', 'svg'] },
  archive: { label: '压缩包', tone: 'bg-info-bg text-info-fg', exts: ['zip', 'rar', '7z', 'tar', 'gz'] },
}

function fileExt(fileName = '') {
  const match = String(fileName).split('.').pop()
  return match && match !== fileName ? match.toLowerCase() : ''
}

function fileCategory(fileName = '') {
  const ext = fileExt(fileName)
  return Object.entries(FILE_CATEGORY_META).find(([, meta]) => meta.exts.includes(ext))?.[0] || 'other'
}

function FileTypeBadge({ fileName = '' }) {
  const ext = fileExt(fileName)
  const category = fileCategory(fileName)
  const meta = FILE_CATEGORY_META[category] || { label: '文件', tone: 'bg-surface-subtle text-ink-3' }
  return (
    <span
      className={`inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg text-2xs font-bold uppercase tracking-wide ${meta.tone}`}
      title={meta.label}
    >
      {ext ? ext.slice(0, 4) : 'FILE'}
    </span>
  )
}

/**
 * 通用项目文件列表：分类/文件名筛选（后端查询）、分页、下载、版本、重命名、删除、下载全部。
 */
export default function FileList({
  files = [],
  loading = false,
  total = 0,
  pageNum = 1,
  pageSize = 10,
  onPageChange,
  onPageSizeChange,
  fileName = '',
  onFileNameChange,
  onSearch,
  category = 'all',
  onCategoryChange,
  onDownload,
  onVersions,
  onRename,
  onDelete,
  onRetryRegister,
  onDownloadAll,
  zipping = false,
  zipPercent = 0,
  zipIndeterminate = false,
  downloadingId = '',
  downloadPercent = 0,
  downloadIndeterminate = false,
  toolbarLeft = null,
}) {
  const hasFilter = !!fileName.trim() || category !== 'all'
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        {toolbarLeft}
        <Button
          variant="default"
          size="sm"
          icon={Download}
          loading={zipping}
          disabled={!files.length && !hasFilter}
          onClick={onDownloadAll}
        >
          下载全部
        </Button>
        {zipping && (
          <ProgressBar
            percent={zipPercent}
            indeterminate={zipIndeterminate}
            size="sm"
            className="w-[120px]"
            showLabel
          />
        )}
        <span className="text-xs text-ink-4">共 {total} 个文件</span>

        <div className="ml-auto flex flex-wrap items-center gap-2">
          <Select
            value={category}
            onChange={(v) => onCategoryChange?.(v)}
            className="w-[128px]"
            options={[{ value: 'all', label: '全部分类' }, ...PROJECT_FILE_CATEGORIES]}
          />
          <SearchInput
            value={fileName}
            onChange={onFileNameChange}
            onKeyDown={(e) => e.key === 'Enter' && onSearch?.()}
            onClear={() => onSearch?.('')}
            placeholder="搜索文件名，回车确认"
            className="w-[220px]"
          />
        </div>
      </div>

      <div className="pm-card overflow-hidden">
        <DataTable
          rowKey="fileId"
          loading={loading}
          data={files}
          minWidth={980}
          empty={
            hasFilter ? undefined : (
              <Empty
                text="还没有项目文件"
                description="可上传需求、设计、报告、合同和经费明细等过程材料，支持一次选择多个文件或拖拽上传。"
              />
            )
          }
          emptyText={hasFilter ? '没有符合筛选条件的文件' : '还没有上传文件'}
          columns={[
            {
              key: 'fileName',
              title: '文件名称',
              render: (f) => {
                const extCategory = fileCategory(f.fileName)
                const typeLabel = FILE_CATEGORY_META[extCategory]?.label || '其他文件'
                return (
                  <div className="flex min-w-0 items-center gap-3">
                    <FileTypeBadge fileName={f.fileName} />
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <p className="truncate font-medium text-ink-1">{f.fileName}</p>
                        {Number(f.isLatest) === 1 && <Tag tone="success">最新</Tag>}
                        {Number(f.registerStatus) === 0 && <Tag tone="default">同步中</Tag>}
                        {Number(f.registerStatus) === 2 && (
                          <span className="inline-flex items-center gap-1" title={f.registerError || ''}>
                            <Tag tone="warning">未同步到文件中心</Tag>
                            {onRetryRegister && (
                              <button
                                type="button"
                                className="text-2xs font-medium text-brand-600 hover:underline"
                                onClick={() => onRetryRegister(f)}
                              >
                                重试
                              </button>
                            )}
                          </span>
                        )}
                      </div>
                      <p className="mt-0.5 text-xs text-ink-4">
                        {typeLabel} · {fileSize(f.sizeBytes || f.size)}
                      </p>
                    </div>
                  </div>
                )
              },
            },
            {
              key: 'version',
              title: '版本',
              width: 92,
              render: (f) => <Tag tone="default">v{Number(f.version) || 1}</Tag>,
            },
            {
              key: 'uploader',
              title: '上传人',
              width: 130,
              render: (f) => (
                <span className="flex items-center gap-2">
                  <Avatar name={f.uploader} size={22} />
                  <span className="truncate">{f.uploader || '未知用户'}</span>
                </span>
              ),
            },
            {
              key: 'createdAt',
              title: '上传时间',
              width: 170,
              render: (f) => <span className="text-xs text-ink-3">{fmtDateTime(f.createdAt)}</span>,
            },
            {
              key: 'op',
              title: '操作',
              width: 230,
              align: 'right',
              render: (f) => (
                <div className="flex flex-col items-end gap-1" onClick={(e) => e.stopPropagation()}>
                  <div className="flex items-center justify-end gap-1">
                    <Button
                      variant="text"
                      size="xs"
                      icon={Download}
                      loading={downloadingId === (f.projectFileId || f.fileId)}
                      disabled={!!downloadingId && downloadingId !== (f.projectFileId || f.fileId)}
                      onClick={() => onDownload?.(f)}
                    >
                      下载
                    </Button>
                    <Button variant="text" size="xs" icon={History} onClick={() => onVersions?.(f)}>版本</Button>
                    <Button variant="text" size="xs" icon={Pencil} onClick={() => onRename?.(f)}>重命名</Button>
                    <Button
                      variant="text"
                      size="xs"
                      icon={Trash2}
                      className="text-danger-fg hover:bg-danger-bg"
                      onClick={() => onDelete?.(f)}
                    >
                      删除
                    </Button>
                  </div>
                  {downloadingId === (f.projectFileId || f.fileId) && (
                    <ProgressBar
                      percent={downloadPercent}
                      indeterminate={downloadIndeterminate}
                      size="sm"
                      className="w-[120px]"
                      showLabel
                    />
                  )}
                </div>
              ),
            },
          ]}
        />
      </div>

      {total > pageSize && (
        <Pagination
          total={total}
          page={pageNum}
          pageSize={pageSize}
          onChange={onPageChange}
          onPageSizeChange={onPageSizeChange}
          pageSizes={[10, 20, 50]}
        />
      )}
    </div>
  )
}