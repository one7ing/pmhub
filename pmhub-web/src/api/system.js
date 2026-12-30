import http from '@/lib/http'

/** 系统管理 */
export const userListApi = (params) => http.get('/system/user/list', params)
export const userAddApi = (data) => http.post('/system/user', data)
export const userEditApi = (data) => http.put('/system/user', data)
export const userDeleteApi = (userId) => http.del(`/system/user/${userId}`)
export const userDetailApi = (userId) => http.get(`/system/user/${userId}`)
export const userProfileUpdateApi = (data) => http.put('/system/user/profile', data)
export const userChangeStatusApi = (data) => http.put('/system/user/changeStatus', data)
export const userResetPwdApi = (data) => http.put('/system/user/resetPwd', data)
export const userAuthRoleGetApi = (userId) => http.get(`/system/user/authRole/${userId}`)
export const userAuthRoleApi = (userId, roleIds) =>
  http.put(`/system/user/authRole?userId=${userId}${roleIds.length ? '&' + roleIds.map((id) => `roleIds=${id}`).join('&') : ''}`)
export const userImportDataApi = (file) => http.upload('/system/user/importData', file, 'file')
export const userImportTemplateApi = () => http.request({ url: '/system/user/importTemplate', method: 'POST', responseType: 'blob' })
export const userExportApi = (params) => http.post('/system/user/export', params || {})
export const userDeptTreeApi = (params) => http.get('/system/user/deptTree', params)

export const roleListApi = (params) => http.get('/system/role/list', params)
export const roleAddApi = (data) => http.post('/system/role', data)
export const roleEditApi = (data) => http.put('/system/role', data)
export const roleDeleteApi = (roleId) => http.del(`/system/role/${roleId}`)
export const roleDetailApi = (roleId) => http.get(`/system/role/${roleId}`)
export const roleOptionApi = () => http.get('/system/role/optionselect')
export const roleChangeStatusApi = (data) => http.put('/system/role/changeStatus', data)
export const roleDataScopeApi = (data) => http.put('/system/role/dataScope', data)
export const roleDeptTreeApi = (roleId) => http.get(`/system/role/deptTree/${roleId}`)
export const roleMenuTreeApi = (roleId) => http.get(`/system/menu/roleMenuTreeselect/${roleId}`)
export const roleExportApi = (params) => http.post('/system/role/export', params || {})
export const roleAllocatedUsersApi = (params) => http.get('/system/role/authUser/allocatedList', params)
export const roleUnallocatedUsersApi = (params) => http.get('/system/role/authUser/unallocatedList', params)
export const roleCancelUserApi = (data) => http.put('/system/role/authUser/cancel', data)
const buildUserIdQuery = (userIds) => {
  const ids = Array.isArray(userIds) ? userIds : [userIds]
  return ids.filter((id) => id !== undefined && id !== null && id !== '').map((id) => `userIds=${id}`).join('&')
}
export const roleCancelAllApi = (roleId, userIds) =>
  http.put(`/system/role/authUser/cancelAll?roleId=${roleId}&${buildUserIdQuery(userIds)}`)
export const roleSelectAllApi = (roleId, userIds) =>
  http.put(`/system/role/authUser/selectAll?roleId=${roleId}&${buildUserIdQuery(userIds)}`)

export const deptListApi = (params, cfg) => http.get('/system/dept/list', params, cfg)
export const deptAddApi = (data) => http.post('/system/dept', data)
export const deptEditApi = (data) => http.put('/system/dept', data)
export const deptDeleteApi = (deptId) => http.del(`/system/dept/${deptId}`)
export const deptDetailApi = (deptId) => http.get(`/system/dept/${deptId}`)
export const deptExcludeApi = (deptId) => http.get(`/system/dept/list/exclude/${deptId}`)

export const menuListApi = (params) => http.get('/system/menu/list', params)
export const menuTreeApi = (params) => http.get('/system/menu/treeselect', params)
export const menuAddApi = (data) => http.post('/system/menu', data)
export const menuEditApi = (data) => http.put('/system/menu', data)
export const menuDeleteApi = (menuId) => http.del('/system/menu/' + menuId)
export const menuDetailApi = (menuId) => http.get(`/system/menu/${menuId}`)

/** 门户首页聚合：没有专门接口时并行拉几个列表 */
export const dashboardAggregate = async () => {
  const [stats, projects, tasks, todoCount] = await Promise.all([
    http.get('/project/statistics').catch(() => null),
    http.post('/project/list', { pageNum: 1, pageSize: 5, type: 'my' }).catch(() => null),
    http.post('/project/task/list', { pageNum: 1, pageSize: 6 }).catch(() => null),
    http.get('/workflow/apply/todo-count').catch(() => null),
  ])
  return { stats, projects, tasks, todoCount }
}
