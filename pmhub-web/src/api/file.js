import http from '@/lib/http'

/**
 * 项目文件统一 API。
 * 页面只依赖本文件，字段兼容统一在 backendAdapter 中处理。
 */
export const listProjectFiles = (params) =>
  http.post('/project/file/list', {
    id: params?.projectId ?? params?.id,
    pageNum: params?.pageNum ?? 1,
    pageSize: params?.pageSize ?? 10,
    fileName: params?.fileName || undefined,
    category: params?.category || undefined,
    includeHistory: params?.includeHistory,
  })

export const uploadProjectFile = (file, { projectId, type = 'project', category = 'process', groupId = '', onProgress } = {}) => {
  const query = new URLSearchParams({ id: projectId, type, category })
  if (groupId) query.set('groupId', groupId)
  return http.upload(`/project/file/upload?${query.toString()}`, file, 'file', onProgress)
}

export const downloadProjectFile = (fileId, onProgress) =>
  http.request({
    url: `/project/file/download/${encodeURIComponent(fileId)}`,
    method: 'GET',
    responseType: 'blob',
    onProgress,
  })

export const batchDownloadProjectFiles = (ids, onProgress) =>
  http.request({
    url: '/project/file/batch-download',
    method: 'POST',
    data: { ids },
    responseType: 'blob',
    onProgress,
  })

export const queryProjectFileIds = (params) =>
  http.post('/project/file/query-ids', {
    id: params?.projectId ?? params?.id,
    fileName: params?.fileName || undefined,
    category: params?.category || undefined,
  })

export const listProjectFileVersions = (params) => http.get('/project/file/versions', params)

export const switchProjectFileLatest = (fileId) =>
  http.post(`/project/file/switch-latest?fileId=${encodeURIComponent(fileId)}`)

export const renameProjectFile = (data) => http.post('/project/file/rename', data)

export const deleteProjectFiles = (data) => http.post('/project/file/delete', data)

/** 手动重试将文件登记到系统文件中心 */
export const retryProjectFileRegister = (fileId) =>
  http.post(`/project/file/${encodeURIComponent(fileId)}/retry-register`)