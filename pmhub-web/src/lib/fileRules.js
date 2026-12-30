/** 文件上传统一约束，与后端 pmhub.file.allowed-extensions 保持一致 */
export const MAX_UPLOAD_SIZE_BYTES = 50 * 1024 * 1024
export const MAX_UPLOAD_SIZE_TEXT = '50MB'

export const FILE_ACCEPT =
  '.bmp,.gif,.jpg,.jpeg,.png,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.html,.htm,.txt,.rar,.zip,.gz,.bz2,.mp4,.avi,.rmvb,.pdf'

/** 项目文件材料分类，与后端 category 枚举保持一致 */
export const PROJECT_FILE_CATEGORIES = [
  { value: 'process', label: '过程材料' },
  { value: 'apply_book', label: '申报书' },
  { value: 'mid_report', label: '中期报告' },
  { value: 'final_report', label: '结题报告' },
  { value: 'other', label: '其他' },
]

export const validatePickedFile = (file) => {
  if (!file) return '未选择文件'
  if (!file.size) return `「${file.name}」是空文件，无法上传`
  if (file.size > MAX_UPLOAD_SIZE_BYTES) return `「${file.name}」超过 ${MAX_UPLOAD_SIZE_TEXT}，无法上传`
  return ''
}