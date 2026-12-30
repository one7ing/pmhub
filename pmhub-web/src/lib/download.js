/** 前端文件下载小工具：统一处理后端二进制落盘与带进度下载 */
import http from '@/lib/http'

/** 后端返回二进制时统一落盘；文件名优先取响应头，否则用调用方给的默认名 */
export function downloadBlob(blob, filename = '导出文件') {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
}

/** 带进度的后端文件下载：onProgress 接收 { loaded, total, percent, indeterminate } */
export async function downloadWithProgress({ url, filename = '导出文件', method = 'GET', params, data, onProgress }) {
  try {
    const blob = await http.download(url, { method, params, data, onProgress })
    downloadBlob(blob, filename)
    return true
  } catch {
    return false
  }
}

/** 统一“请求后端二进制并落盘”：请求层已解析 JSON 错误并 toast，这里只兜底避免未处理异常 */
export async function downloadFromApi(requestFn, filename = '导出文件') {
  try {
    const blob = await requestFn()
    downloadBlob(blob, filename)
    return true
  } catch {
    return false
  }
}

