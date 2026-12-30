const ROLE_NAME_KEYS = {
  超级管理员: 'admin',
  普通用户: 'common',
  项目经理: 'project_manager',
  部门负责人: 'dept_leader',
  管理层: 'management',
  项目成员: 'member',
}

/** 角色统一使用同一颜色（蓝底白图形），用不同实心图形区分职责 */
const ROLE_ICONS = {
  admin: 'shield',
  common: 'user',
  project_manager: 'briefcase',
  dept_leader: 'building',
  management: 'crown',
  member: 'users',
}

const DEFAULT_ROLE_ICON = 'user'

export function getRoleKey(role = {}) {
  const roleName = String(role.roleName || role.name || '').trim()
  return role.roleKey || ROLE_NAME_KEYS[roleName] || ''
}

export function isSuperAdminRole(role = {}) {
  const roleName = String(role.roleName || role.name || '')
  return role.roleId === 1
    || role.roleId === '1'
    || role.roleKey === 'admin'
    || roleName.includes('超级管理员')
}

/** 角色标签统一使用品牌主色，不再按角色分配多种颜色 */
export function getRoleTone() {
  return 'primary'
}

/** 角色图标底座统一颜色，明暗主题通过品牌变量适配 */
export function getRoleIconClass() {
  return 'bg-brand-50 text-brand-600'
}

/** 按角色返回对应的实心图标资源名（public/icons/solid） */
export function getRoleIcon(role = {}) {
  if (isSuperAdminRole(role)) return ROLE_ICONS.admin
  const key = getRoleKey(role)
  return ROLE_ICONS[key] || DEFAULT_ROLE_ICON
}

export function getRoleInitial(name = '') {
  const first = String(name).trim()[0]
  if (!first) return '角'
  return /[a-zA-Z]/.test(first) ? first.toUpperCase() : first
}