import { toast } from '@/ui/Toast'
import { adaptRequest, adaptResponse } from '@/lib/backendAdapter'

export const TOKEN_KEY = 'pmhub_token'

export const getToken = () => localStorage.getItem(TOKEN_KEY) || ''

export const setToken = (t) => {
  if (t) localStorage.setItem(TOKEN_KEY, t)
  else localStorage.removeItem(TOKEN_KEY)
}

/** 统一响应体：{ code, msg, data }，code=200 视为成功 */
function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'code' in payload) {
    const code = Number(payload.code ?? 200)
    if (code === 200) {
      // 有些接口把 rows/total/roles 直接放在顶层，data 为 null；保留完整结构给页面用
      if (payload.data === null || payload.data === undefined) return payload
      return payload.data
    }
    const err = new Error(payload.msg || '请求失败')
    err.code = code
    throw err
  }
  return payload
}

let onUnauthorized = null
/** 由 AuthGuard 注册：会话失效时回登录页 */
export const setUnauthorizedHandler = (fn) => {
  onUnauthorized = fn
}

const MOCK = String(import.meta.env.VITE_USE_MOCK ?? 'true') === 'true'

async function mockAdapter(config) {
  const { mockRequest } = await import('@/mock')
  return mockRequest(config)
}

const service = {
  async request({ url, method = 'GET', params, data, responseType, headers, silent = false, onProgress }) {
    if (MOCK) {
      // 模拟一点网络延迟，loading 态才看得出来
      await new Promise((r) => setTimeout(r, 220))
      const payload = await mockAdapter({ url, method, params, data })
      return unwrap(payload)
    }
    // 二进制下载统一走 XHR，才能拿到下载进度；错误响应仍按 JSON 解析提示
    if (responseType === 'blob') {
      return service.download(url, { method, params, data, headers, silent, onProgress })
    }

    const adapted = adaptRequest({ url, params, data })
    const reqParams = adapted.params
    const reqData = adapted.data

    const qs = reqParams
      ? '?' +
        Object.entries(reqParams)
          .filter(([, v]) => v !== undefined && v !== null && v !== '')
          .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
          .join('&')
      : ''

    const controller = responseType === 'blob' ? new AbortController() : null
    const timeoutId = controller ? setTimeout(() => controller.abort(), 60000) : null
    let res
    try {
      res = await fetch(`/dev-api${url}${qs}`, {
        method,
        headers: {
          'Content-Type': 'application/json;charset=utf-8',
          ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
          ...headers,
        },
        body: method === 'GET' || method === 'HEAD' ? undefined : JSON.stringify(reqData ?? {}),
        signal: controller?.signal,
      })
    } catch (error) {
      if (error?.name === 'AbortError') {
        const msg = '导出/下载超时，请缩小筛选范围后重试'
        toast.error(msg)
        throw Object.assign(new Error(msg), { code: 408 })
      }
      const msg = '网络异常，请检查网络后重试'
      if (!silent) toast.error(msg)
      throw error
    } finally {
      if (timeoutId) clearTimeout(timeoutId)
    }

    if (responseType === 'blob') {
      const contentType = res.headers.get('content-type') || ''
      if (!res.ok || contentType.includes('application/json')) {
        const text = await res.text().catch(() => '')
        let msg = '下载失败'
        try {
          const payload = text ? JSON.parse(text) : null
          msg = payload?.msg || msg
        } catch {
          if (text) msg = text
        }
        if (res.status === 401) {
          setToken('')
          onUnauthorized?.()
        }
        toast.error(msg)
        throw Object.assign(new Error(msg), { code: res.status })
      }
      return res.blob()
    }

    const text = await res.text()
    let payload
    try {
      payload = text ? JSON.parse(text) : {}
    } catch {
      payload = { code: res.status, msg: text }
    }

    const code = Number(payload?.code ?? res.status)
    if (code === 401) {
      setToken('')
      onUnauthorized?.()
      throw Object.assign(new Error('登录状态已失效'), { code: 401 })
    }
    if (code !== 200 || !res.ok) {
      const msg = payload?.msg || `请求失败（${res.status}）`
      if (!silent) toast.error(msg)
      throw Object.assign(new Error(msg), { code })
    }
    return unwrap(await adaptResponse({ url, payload }))
  },

  /**
   * XHR 下载：支持 onprogress 回调（{ loaded, total, percent, indeterminate }），
   * 后端返回 JSON 错误体时解析 msg 并 toast，与服务端统一错误格式保持一致。
   */
  download(url, { method = 'GET', params, data, headers, silent = false, onProgress, timeout = 300000 } = {}) {
    return new Promise((resolve, reject) => {
      const qs = params
        ? '?' +
          Object.entries(params)
            .filter(([, v]) => v !== undefined && v !== null && v !== '')
            .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
            .join('&')
        : ''
      const xhr = new XMLHttpRequest()
      xhr.open(method, `/dev-api${url}${qs}`)
      xhr.responseType = 'blob'
      xhr.timeout = timeout
      const token = getToken()
      if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`)
      const hasBody = method !== 'GET' && method !== 'HEAD'
      if (hasBody) xhr.setRequestHeader('Content-Type', 'application/json;charset=utf-8')
      if (headers) {
        Object.entries(headers).forEach(([k, v]) => v !== undefined && xhr.setRequestHeader(k, v))
      }
      const report = (loaded, total) => {
        if (typeof onProgress !== 'function') return
        const indeterminate = !total || total <= 0
        const percent = indeterminate ? null : Math.max(0, Math.min(100, Math.round((loaded / total) * 100)))
        onProgress({ loaded, total: total || 0, percent, indeterminate })
      }
      xhr.onprogress = (event) => {
        const headerTotal = Number(xhr.getResponseHeader('Content-Length')) || 0
        const total = event.lengthComputable && event.total > 0 ? event.total : headerTotal
        report(event.loaded, total)
      }
      xhr.onload = async () => {
        const contentType = xhr.getResponseHeader('content-type') || ''
        if (xhr.status === 401) {
          setToken('')
          onUnauthorized?.()
          const msg = '登录状态已失效'
          if (!silent) toast.error(msg)
          reject(Object.assign(new Error(msg), { code: 401 }))
          return
        }
        if (xhr.status < 200 || xhr.status >= 300 || contentType.includes('application/json')) {
          let msg = '下载失败，请稍后重试'
          try {
            const text = xhr.response ? await xhr.response.text() : ''
            const payload = text ? JSON.parse(text) : null
            msg = payload?.msg || msg
          } catch {
            /* 非 JSON 错误体沿用默认文案 */
          }
          if (!silent) toast.error(msg)
          reject(Object.assign(new Error(msg), { code: xhr.status || 500 }))
          return
        }
        const blob = xhr.response
        const total = Number(xhr.getResponseHeader('Content-Length')) || blob?.size || 0
        if (typeof onProgress === 'function') {
          onProgress({ loaded: total, total, percent: 100, indeterminate: false })
        }
        resolve(blob)
      }
      xhr.onerror = () => {
        const msg = '网络异常，下载失败'
        if (!silent) toast.error(msg)
        reject(new Error(msg))
      }
      xhr.ontimeout = () => {
        const msg = '下载超时，请稍后重试或缩小文件范围'
        if (!silent) toast.error(msg)
        reject(Object.assign(new Error(msg), { code: 408 }))
      }
      xhr.onabort = () => {
        reject(Object.assign(new Error('下载已取消'), { code: 499 }))
      }
      xhr.send(hasBody ? JSON.stringify(data ?? {}) : undefined)
    })
  },

  upload(url, file, field = 'file', onProgress) {
    const form = new FormData()
    const files = Array.isArray(file) ? file : [file]
    files.forEach((f) => form.append(field, f))

    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest()
      xhr.open('POST', `/dev-api${url}`)
      const token = getToken()
      if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`)
      xhr.upload.onprogress = (event) => {
        if (typeof onProgress === 'function' && event.lengthComputable) {
          onProgress(Math.round((event.loaded / event.total) * 100), event)
        }
      }
      xhr.onload = () => {
        const text = xhr.responseText || ''
        let payload
        try {
          payload = text ? JSON.parse(text) : {}
        } catch {
          payload = { code: xhr.status, msg: text }
        }
        const code = Number(payload?.code ?? xhr.status)
        if (code === 401) {
          setToken('')
          onUnauthorized?.()
          reject(Object.assign(new Error('登录状态已失效'), { code: 401 }))
          return
        }
        if (code !== 200 || xhr.status < 200 || xhr.status >= 300) {
          const msg = payload?.msg || `上传失败（${xhr.status}）`
          toast.error(msg)
          reject(Object.assign(new Error(msg), { code }))
          return
        }
        if (typeof onProgress === 'function') onProgress(100)
        resolve(unwrap(payload))
      }
      xhr.onerror = () => {
        const msg = '网络异常，上传失败'
        toast.error(msg)
        reject(new Error(msg))
      }
      xhr.send(form)
    })
  },

  get: (url, params, cfg) => service.request({ url, method: 'GET', params, ...cfg }),
  post: (url, data, cfg) => service.request({ url, method: 'POST', data, ...cfg }),
  put: (url, data, cfg) => service.request({ url, method: 'PUT', data, ...cfg }),
  del: (url, data, cfg) => service.request({ url, method: 'DELETE', data, ...cfg }),
}

export default service
