import { useRef, useState } from 'react'
import { Upload } from 'lucide-react'
import { Button, Select, toast } from '@/ui'
import { uploadProjectFile } from '@/api/file'
import { cn } from '@/lib/cn'
import { FILE_ACCEPT, PROJECT_FILE_CATEGORIES, validatePickedFile } from '@/lib/fileRules'
import ProgressBar from '@/components/file/ProgressBar'

/**
 * 通用项目文件上传组件：点击/拖拽、分类选择、大小与空文件前置校验、XHR 进度。
 */
export default function FileUpload({
  projectId,
  category = 'process',
  onCategoryChange,
  showCategory = false,
  groupId = '',
  categories = PROJECT_FILE_CATEGORIES,
  buttonText = '上传文件',
  variant = 'primary',
  size = 'sm',
  icon = Upload,
  className,
  dropzone = false,
  showProgress = true,
  multiple = true,
  disabled = false,
  onUploaded,
}) {
  const inputRef = useRef(null)
  const [uploading, setUploading] = useState(false)
  const [percent, setPercent] = useState(0)
  const [dragging, setDragging] = useState(false)
  const effectiveCategory = groupId ? category : category

  const uploadFiles = async (picked) => {
    if (!picked.length || uploading) return
    for (const file of picked) {
      const error = validatePickedFile(file)
      if (error) {
        toast.error(error)
        return
      }
    }
    setUploading(true)
    setPercent(0)
    try {
      for (let index = 0; index < picked.length; index += 1) {
        const file = picked[index]
        await uploadProjectFile(file, {
          projectId,
          category: effectiveCategory,
          groupId,
          onProgress: (p) => {
            const weighted = ((index + p / 100) / picked.length) * 100
            setPercent(Math.min(99, Math.round(weighted)))
          },
        })
      }
      setPercent(100)
      toast.success(groupId ? '新版本已上传' : `已上传 ${picked.length} 个文件`)
      await onUploaded?.()
    } catch {
      /* 请求层已统一提示错误 */
    } finally {
      setUploading(false)
      setPercent(0)
      if (inputRef.current) inputRef.current.value = ''
    }
  }

  const handlePick = (event) => {
    const picked = Array.from(event.target.files || [])
    uploadFiles(picked)
  }

  const handleDrop = (event) => {
    event.preventDefault()
    setDragging(false)
    if (!dropzone || uploading) return
    const picked = Array.from(event.dataTransfer?.files || [])
    if (picked.length) uploadFiles(picked)
  }

  const trigger = () => inputRef.current?.click()

  return (
    <div
      className={cn(
        dropzone && 'rounded-lg border border-dashed border-line-2 p-2 transition-colors',
        dropzone && dragging && 'border-brand-500 bg-brand-50/60',
        className
      )}
      onDragOver={(e) => {
        if (!dropzone) return
        e.preventDefault()
        setDragging(true)
      }}
      onDragLeave={() => dropzone && setDragging(false)}
      onDrop={handleDrop}
    >
      <div className="flex flex-wrap items-center gap-2">
        {showCategory && !groupId && (
          <Select
            value={category}
            onChange={onCategoryChange}
            className="w-[132px]"
            options={categories}
          />
        )}
        <Button
          type="button"
          variant={variant}
          size={size}
          icon={icon}
          loading={uploading}
          disabled={disabled}
          onClick={trigger}
        >
          {uploading ? `上传中 ${percent}%` : buttonText}
        </Button>
        <input
          ref={inputRef}
          type="file"
          multiple={multiple}
          accept={FILE_ACCEPT}
          className="hidden"
          onChange={handlePick}
        />
        {dropzone && (
          <span className="text-xs text-ink-4">
            {uploading ? `正在上传 ${percent}%` : '支持点击选择或拖拽文件到此处上传'}
          </span>
        )}
      </div>
      {showProgress && uploading && (
        <ProgressBar percent={percent} size="md" className="mt-2" showLabel />
      )}
    </div>
  )
}