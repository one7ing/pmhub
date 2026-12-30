import { useRef, useState } from 'react'
import { Upload } from 'lucide-react'
import { Button, toast } from '@/ui'
import { MAX_UPLOAD_SIZE_BYTES, MAX_UPLOAD_SIZE_TEXT } from '@/lib/fileRules'
import ProgressBar from '@/components/file/ProgressBar'

/**
 * 通用异步导入按钮：选择 Excel 文件后创建导入任务，上传过程显示进度条。
 */
export default function ImportButton({
  importApi,
  onCreated,
  label = '从 Excel 导入',
  accept = '.xls,.xlsx',
  icon = Upload,
  variant = 'default',
  size = 'sm',
  disabled = false,
}) {
  const inputRef = useRef(null)
  const [importing, setImporting] = useState(false)
  const [percent, setPercent] = useState(0)

  const handlePick = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || importing) return
    if (!/\.(xlsx|xls)$/i.test(file.name)) {
      toast.error('仅支持 .xls、.xlsx 格式文件')
      return
    }
    if (!file.size) {
      toast.error('导入文件不能为空')
      return
    }
    if (file.size > MAX_UPLOAD_SIZE_BYTES) {
      toast.error(`导入文件不能超过 ${MAX_UPLOAD_SIZE_TEXT}`)
      return
    }
    setImporting(true)
    setPercent(0)
    try {
      const task = await importApi(file, (p) => setPercent(Math.max(0, Math.min(99, Number(p) || 0))))
      if (task?.reused) toast.info('已有相同任务处理中，已为你定位到该任务')
      else toast.success('导入任务已创建，完成后可在任务中心查看结果')
      onCreated?.(task)
    } catch {
      /* 请求层已统一提示 */
    } finally {
      setImporting(false)
      setPercent(0)
    }
  }

  return (
    <div className="inline-flex flex-col gap-1.5">
      <Button
        variant={variant}
        size={size}
        icon={icon}
        loading={importing}
        disabled={disabled || importing}
        onClick={() => inputRef.current?.click()}
      >
        {importing ? `上传中 ${percent}%` : label}
      </Button>
      {importing && <ProgressBar percent={percent} size="sm" className="w-[132px]" />}
      <input ref={inputRef} type="file" accept={accept} className="hidden" onChange={handlePick} />
    </div>
  )
}