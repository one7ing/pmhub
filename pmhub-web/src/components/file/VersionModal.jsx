import { Download } from 'lucide-react'
import { Button, DataTable, Modal, Tag, toast } from '@/ui'
import { fmtDate, fileSize } from '@/lib/format'
import { switchProjectFileLatest } from '@/api/file'
import FileUpload from './FileUpload'

/**
 * 文件历史版本弹窗：展示版本记录、下载历史版本、设为最新、上传新版本。
 */
export default function VersionModal({
  open,
  file,
  versions = [],
  projectId,
  onClose,
  onDownload,
  onSwitchLatest,
  onUploaded,
}) {
  const handleSwitchLatest = async (version) => {
    try {
      await switchProjectFileLatest(version.projectFileId)
      toast.success('已切换为最新版本')
      await onSwitchLatest?.(version)
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`历史版本 · ${file?.fileName || ''}`}
      width={680}
      footer={
        <div className="flex w-full items-center justify-between">
          <FileUpload
            projectId={projectId}
            groupId={file?.groupId}
            category={file?.category || file?.bizType || 'process'}
            buttonText="上传新版本"
            variant="primary"
            multiple={false}
            showProgress={false}
            disabled={!file?.groupId}
            onUploaded={onUploaded}
          />
          <Button onClick={onClose}>关闭</Button>
        </div>
      }
    >
      <div className="overflow-hidden rounded border border-line-2">
        <DataTable
          data={versions}
          rowKey="projectFileId"
          columns={[
            { key: 'version', title: '版本', width: 70, render: (v) => <span className="font-mono text-xs">v{v.version}</span> },
            { key: 'fileName', title: '文件名', render: (v) => <span className="text-ink-1">{v.fileName}</span> },
            { key: 'fileSize', title: '大小', width: 90, render: (v) => <span className="text-xs text-ink-3">{fileSize(v.sizeBytes || Number(v.fileSize || 0) * 1024)}</span> },
            { key: 'createdTime', title: '上传时间', width: 140, render: (v) => <span className="text-xs text-ink-4">{fmtDate(v.createdTime, 'YYYY-MM-DD HH:mm')}</span> },
            { key: 'isLatest', title: '最新', width: 70, render: (v) => Number(v.isLatest) === 1 ? <Tag tone="success">当前</Tag> : null },
            {
              key: 'op',
              title: '操作',
              width: 170,
              align: 'right',
              render: (v) => (
                <div className="flex items-center justify-end gap-1">
                  <Button variant="text" size="xs" icon={Download} onClick={() => onDownload?.(v)}>下载</Button>
                  {Number(v.isLatest) !== 1 && (
                    <Button variant="text" size="xs" onClick={() => handleSwitchLatest(v)}>设为最新</Button>
                  )}
                </div>
              ),
            },
          ]}
        />
      </div>
    </Modal>
  )
}