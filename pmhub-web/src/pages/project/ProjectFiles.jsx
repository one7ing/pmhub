import { useCallback, useEffect, useState } from 'react'
import { Button, ConfirmModal, Field, Input, Modal, toast } from '@/ui'
import {
  batchDownloadProjectFiles,
  deleteProjectFiles,
  downloadProjectFile,
  listProjectFileVersions,
  listProjectFiles,
  queryProjectFileIds,
  renameProjectFile,
  retryProjectFileRegister,
} from '@/api/file'
import FileList from '@/components/file/FileList'
import FileUpload from '@/components/file/FileUpload'
import VersionModal from '@/components/file/VersionModal'
import { downloadBlob } from '@/lib/download'
import ProgressBar from '@/components/file/ProgressBar'

/**
 * 项目详情 →「文件」：沿用项目文件中心的上传、版本、重命名与批量下载能力，
 * 布局改为白底无边框列表，与 ONES 详情页一致。
 */
export default function ProjectFiles({ projectId, projectName }) {
  const [files, setFiles] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [kw, setKw] = useState('')
  const [category, setCategory] = useState('all')
  const [uploadCategory, setUploadCategory] = useState('process')
  const [zipping, setZipping] = useState(false)
  const [zipProgress, setZipProgress] = useState({ percent: 0, indeterminate: true })
  const [downloadProgress, setDownloadProgress] = useState({ fileId: '', percent: 0, indeterminate: true })
  const [versionsOpen, setVersionsOpen] = useState(false)
  const [versionFile, setVersionFile] = useState(null)
  const [versions, setVersions] = useState([])
  const [fileToDelete, setFileToDelete] = useState(null)
  const [fileToRename, setFileToRename] = useState(null)
  const [renameName, setRenameName] = useState('')
  const [renameSaving, setRenameSaving] = useState(false)

  const loadFiles = useCallback(
    async (overrides = {}) => {
      const nextPage = overrides.pageNum ?? page
      const nextPageSize = overrides.pageSize ?? pageSize
      const nextKeyword = overrides.fileName ?? kw
      const nextCategory = overrides.category ?? category
      setLoading(true)
      try {
        const fresh = await listProjectFiles({
          projectId,
          pageNum: nextPage,
          pageSize: nextPageSize,
          fileName: nextKeyword.trim() || undefined,
          category: nextCategory !== 'all' ? nextCategory : undefined,
        })
        setFiles(fresh?.list || [])
        setTotal(Number(fresh?.total) || 0)
      } catch {
        setFiles([])
        setTotal(0)
      } finally {
        setLoading(false)
      }
    },
    [projectId, page, pageSize, kw, category]
  )

  useEffect(() => {
    loadFiles({ pageNum: 1 })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [projectId])

  const handleSearch = async (value) => {
    const keyword = typeof value === 'string' ? value : kw
    if (typeof value === 'string') setKw(value)
    await loadFiles({ fileName: keyword, pageNum: 1 })
  }

  const handleCategoryChange = async (value) => {
    setCategory(value)
    await loadFiles({ category: value, pageNum: 1 })
  }

  const downloadFile = async (f) => {
    const fileId = f.projectFileId || f.fileId
    if (!fileId) return toast.warning('该文件缺少下载标识')
    if (downloadProgress.fileId) return
    setDownloadProgress({ fileId, percent: 0, indeterminate: true })
    try {
      const blob = await downloadProjectFile(fileId, ({ percent, indeterminate }) =>
        setDownloadProgress({ fileId, percent: percent ?? 0, indeterminate: !!indeterminate })
      )
      downloadBlob(blob, f.fileName)
    } catch {
      /* 请求层已提示 */
    } finally {
      setDownloadProgress({ fileId: '', percent: 0, indeterminate: true })
    }
  }

  const downloadAllFiles = async () => {
    if (zipping) return
    setZipping(true)
    setZipProgress({ percent: 0, indeterminate: true })
    try {
      const ids = await queryProjectFileIds({
        projectId,
        fileName: kw.trim() || undefined,
        category: category !== 'all' ? category : undefined,
      })
      const idList = (Array.isArray(ids) ? ids : ids?.data || []).filter(Boolean)
      if (!idList.length) return toast.warning('当前筛选条件下没有可下载的文件')
      const blob = await batchDownloadProjectFiles(idList, ({ percent, indeterminate }) =>
        setZipProgress({ percent: percent ?? 0, indeterminate: !!indeterminate })
      )
      downloadBlob(blob, `${projectName || '项目'}-项目文件.zip`)
    } catch {
      /* 请求层已提示 */
    } finally {
      setZipping(false)
      setZipProgress({ percent: 0, indeterminate: true })
    }
  }

  const openVersions = async (f) => {
    setVersionFile(f)
    setVersionsOpen(true)
    setVersions([])
    try {
      const r = await listProjectFileVersions({ groupId: f.groupId, projectId, bizType: f.category })
      setVersions(Array.isArray(r) ? r : r?.list || [])
    } catch {
      setVersions([])
    }
  }

  const retryRegister = async (f) => {
    const fileId = f.projectFileId || f.fileId
    if (!fileId) return
    try {
      const status = await retryProjectFileRegister(fileId)
      if (Number(status) === 1) toast.success('已同步到文件中心')
      else toast.warning('同步仍未成功，稍后会自动重试或可再次手动重试')
      await loadFiles()
    } catch {
      /* 请求层已提示 */
    }
  }

  const openRename = (f) => {
    setFileToRename(f)
    setRenameName(f.fileName || '')
  }

  const submitRename = async () => {
    if (!fileToRename) return
    const name = renameName.trim()
    if (!name) return toast.warning('文件名不能为空')
    setRenameSaving(true)
    try {
      await renameProjectFile({ projectFileId: fileToRename.projectFileId || fileToRename.fileId, fileName: name })
      toast.success('文件名已更新')
      setFileToRename(null)
      await loadFiles()
    } catch {
      /* 请求层已提示 */
    } finally {
      setRenameSaving(false)
    }
  }

  const confirmRemoveFile = async () => {
    if (!fileToDelete) return
    try {
      await deleteProjectFiles({ projectId, fileVOList: [{ projectFileId: fileToDelete.fileId }] })
      toast.success('文件已删除')
      const nextPage = files.length === 1 && page > 1 ? page - 1 : page
      setPage(nextPage)
      await loadFiles({ pageNum: nextPage })
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 pb-3">
        <div>
          <h3 className="text-[14px] font-semibold text-ink-0">项目文件</h3>
          <p className="mt-0.5 text-xs text-ink-4">集中管理项目过程材料与交付物，支持多版本与批量下载。</p>
        </div>
        <FileUpload
          projectId={projectId}
          category={uploadCategory}
          onCategoryChange={setUploadCategory}
          showCategory
          dropzone
          onUploaded={loadFiles}
        />
      </div>

      <div className="pm-card overflow-hidden">
        <FileList
          files={files}
          loading={loading}
          total={total}
          pageNum={page}
          pageSize={pageSize}
          onPageChange={(p) => {
            setPage(p)
            loadFiles({ pageNum: p })
          }}
          onPageSizeChange={(s) => {
            setPageSize(s)
            setPage(1)
            loadFiles({ pageSize: s, pageNum: 1 })
          }}
          fileName={kw}
          onFileNameChange={(v) => {
            setKw(v)
            if (!v.trim()) loadFiles({ fileName: '', pageNum: 1 })
          }}
          onSearch={handleSearch}
          category={category}
          onCategoryChange={handleCategoryChange}
          onDownload={downloadFile}
          onVersions={openVersions}
          onRename={openRename}
          onDelete={setFileToDelete}
          onRetryRegister={retryRegister}
          onDownloadAll={downloadAllFiles}
          zipping={zipping}
          zipPercent={zipProgress.percent}
          zipIndeterminate={zipProgress.indeterminate}
          downloadingId={downloadProgress.fileId}
          downloadPercent={downloadProgress.percent}
          downloadIndeterminate={downloadProgress.indeterminate}
        />
      </div>

      <VersionModal
        open={versionsOpen}
        file={versionFile}
        versions={versions}
        projectId={projectId}
        onClose={() => setVersionsOpen(false)}
        onDownload={downloadFile}
        onSwitchLatest={async () => {
          await openVersions(versionFile)
          await loadFiles()
        }}
        onUploaded={async () => {
          await openVersions(versionFile)
          await loadFiles()
        }}
      />

      <Modal
        open={!!fileToRename}
        onClose={() => setFileToRename(null)}
        title="重命名文件"
        width={520}
        footer={
          <>
            <Button variant="default" onClick={() => setFileToRename(null)}>
              取消
            </Button>
            <Button variant="primary" loading={renameSaving} onClick={submitRename}>
              保存
            </Button>
          </>
        }
      >
        <Field label="文件名" required>
          <Input
            value={renameName}
            maxLength={180}
            onChange={(e) => setRenameName(e.target.value)}
            onPressEnter={submitRename}
            placeholder="请输入包含扩展名的文件名"
          />
        </Field>
      </Modal>

      <ConfirmModal
        open={!!fileToDelete}
        onClose={() => setFileToDelete(null)}
        title="删除文件"
        content={`确定删除「${fileToDelete?.fileName || ''}」吗？删除当前版本后，系统会自动展示上一版本；全部版本需逐个删除。`}
        danger
        confirmText="删除文件"
        onConfirm={confirmRemoveFile}
      />
    </div>
  )
}