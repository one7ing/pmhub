import http from '@/lib/http'

/** 认证 / 用户信息 / 动态菜单 */
export const loginApi = (data) => http.post('/auth/login', data)
export const logoutApi = () => http.del('/auth/logout')
export const getInfoApi = () => http.get('/system/user/getInfo')
export const getRoutersApi = () => http.get('/system/menu/getRouters')
export const getProfileApi = () => http.get('/system/user/profile')
export const updateProfileApi = (data) => http.put('/system/user/profile', data)
export const updatePwdApi = (data) => http.put('/system/user/profile/updatePwd', data)
