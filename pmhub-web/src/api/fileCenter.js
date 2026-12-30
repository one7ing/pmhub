import http from '@/lib/http'

export const fileCenterPageApi = (params) => http.post('/system/file-center/page', params)

export const fileCenterUploadersApi = () => http.get('/system/file-center/uploaders')

export const fileCenterDownloadApi = (id) =>
  http.request({
    url: `/system/file-center/download/${encodeURIComponent(id)}`,
    method: 'GET',
    responseType: 'blob',
  })