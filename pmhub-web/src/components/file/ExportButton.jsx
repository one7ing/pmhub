import { useCallback, useState } from 'react'
import { Download } from 'lucide-react'
import { Button, toast } from '@/ui'

/**
 * 异步导出统一动作：创建任务后提示并交给调用方打开任务中心。
 */
export function useExportAction({ onCreated } = {}) {
  const [exporting, setExporting] = useState(false)
  const runExport = useCallback(
    async (action, successText = '导出任务已创建，完成后可在任务中心下载') => {
      if (exporting) return null
      setExporting(true)
      try {
        const task = await action()
        if (task?.reused) toast.info('已有相同任务处理中，已为你定位到该任务')
        else toast.success(successText)
        onCreated?.(task)
        return task
      } catch {
        /* 请求层已统一提示 */
        return null
      } finally {
        setExporting(false)
      }
    },
    [exporting, onCreated]
  )
  return { exporting, runExport }
}

/**
 * 通用异步导出按钮：点击创建异步导出任务，加载中禁用防重复提交。
 */
export default function ExportButton({
  action,
  successText,
  onCreated,
  children,
  label,
  icon = Download,
  ...buttonProps
}) {
  const { exporting, runExport } = useExportAction({ onCreated })
  return (
    <Button
      {...buttonProps}
      icon={icon}
      loading={exporting}
      disabled={buttonProps.disabled || exporting}
      onClick={() => runExport(action, successText)}
    >
      {children || label || '导出'}
    </Button>
  )
}