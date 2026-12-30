import http from '@/lib/http'

/** 系统通用文件上传：上传后统一在文件管理中心的“系统文件”中查看 */
export const systemFileUploadApi = (file) => http.upload('/system/file/upload', file)
export const systemFilesUploadApi = (files) => http.upload('/system/file/uploads', files, 'files')