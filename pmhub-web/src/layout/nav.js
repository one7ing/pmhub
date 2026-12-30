/**
 * 侧边栏导航：应用为分组，子级 = modules（协作）+ subModules（汇总）。
 * 模块与子模块上可带 group 标题，侧边栏按组渲染小号灰字组标题（折叠态不显示）。
 * perm 为访问该模块所需权限点；空表示登录即可见，管理端模块仅超管可见（adminOnly）。
 * icon 字段为 Element Plus 风格内联图标名（见 @/ui/ElIcon），不再使用 lucide 图标。
 */
export const APPS = [
  {
    key: 'workbench',
    label: '工作台',
    icon: 'DataAnalysis',
    modules: [{ key: 'overview', label: '概览', path: '/', icon: 'DataAnalysis' }],
  },
  {
    key: 'project',
    label: '项目管理',
    icon: 'Folder',
    modules: [
      { key: 'projects', label: '项目', path: '/projects', icon: 'Folder', group: '协作', perm: 'project:manage:list' },
      { key: 'workitems', label: '工作项', path: '/work-items', icon: 'Files', group: '协作', perm: 'project:task:list' },
    ],
    subModules: [
      { key: 'ledger', label: '项目台账', path: '/ledger', icon: 'Files', group: '汇总', perm: 'project:ledger:list' },
      { key: 'budget', label: '预算经费', path: '/budget', icon: 'Money', group: '汇总', perm: 'project:expense:list' },
      { key: 'landingTasks', label: '落地任务', path: '/project/landing-tasks', icon: 'Refresh', group: '汇总', perm: 'project:landing:task:list' },
    ],
  },
  {
    key: 'test',
    label: '测试管理',
    icon: 'Document',
    modules: [
      { key: 'overview', label: '概览', path: '/test/overview', icon: 'DataAnalysis', perm: 'test:overview:view' },
      { key: 'cases', label: '用例', path: '/test/cases', icon: 'Document', perm: 'test:case:list' },
      { key: 'plans', label: '计划', path: '/test/plans', icon: 'Files', perm: 'test:plan:list' },
      { key: 'reports', label: '测试', path: '/test/reports', icon: 'DataAnalysis', perm: 'test:report:list' },
    ],
  },
  {
    key: 'apply',
    label: '申报审批',
    icon: 'Stamp',
    modules: [
      { key: 'my', label: '申报记录', path: '/apply', icon: 'Stamp', perm: 'workflow:apply:list' },
      { key: 'todo', label: '待办审批', path: '/apply?tab=todo', icon: 'Check', perm: 'workflow:apply:todo' },
      { key: 'flow', label: '审批类型管理', path: '/apply/flow', icon: 'Setting', perm: 'workflow:flow:manage' },
      { key: 'outbox', label: '通知发件箱', path: '/apply/outbox', icon: 'Message', perm: 'workflow:notify:outbox' },
      { key: 'dispatch', label: '投递任务', path: '/apply/dispatch-tasks', icon: 'Refresh', perm: 'workflow:landing:dispatch:list' },
    ],
  },
  {
    key: 'notify',
    label: '提醒中心',
    icon: 'Bell',
    modules: [{ key: 'all', label: '通知', path: '/notify', icon: 'Bell', perm: 'workflow:notify:list' }],
  },
  {
    key: 'monitor',
    label: '监控中心',
    icon: 'Monitor',
    modules: [
      { key: 'center', label: '运行与业务监控', path: '/monitor', icon: 'Monitor', perm: 'monitor:view' },
      { key: 'alerts', label: '告警看板', path: '/monitor/alerts', icon: 'Bell', perm: 'monitor:view' },
    ],
  },
  {
    key: 'system',
    label: '系统管理',
    icon: 'Setting',
    modules: [
      { key: 'users', label: '用户管理', path: '/system/users', icon: 'User', perm: 'system:user:list' },
      { key: 'roles', label: '角色管理', path: '/system/roles', icon: 'UserFilled', perm: 'system:role:list' },
      { key: 'depts', label: '部门管理', path: '/system/depts', icon: 'OfficeBuilding', perm: 'system:dept:list' },
      { key: 'menus', label: '菜单管理', path: '/system/menus', icon: 'Menu', perm: 'system:menu:list' },
      { key: 'settings', label: '系统配置', path: '/system/settings', icon: 'Tools', perm: 'system:config:list' },
      { key: 'fileCenter', label: '文件管理中心', path: '/system/files', icon: 'Folder', adminOnly: true },
      { key: 'taskCenter', label: '任务中心', path: '/system/task-center', icon: 'Refresh', adminOnly: true },
    ],
  },
]

/** 路由 → 应用/模块，用于顶栏面包屑与侧栏高亮 */
export function resolveRoute(pathname, search = '') {
  const path = pathname || '/'
  const tab = new URLSearchParams(search).get('tab')

  if (path.startsWith('/test/overview')) return { app: 'test', module: 'overview' }
  if (path.startsWith('/test/plans')) return { app: 'test', module: 'plans' }
  if (path.startsWith('/test/reports')) return { app: 'test', module: 'reports' }
  if (path.startsWith('/test')) return { app: 'test', module: 'cases' }
  if (path.startsWith('/monitor/alerts')) return { app: 'monitor', module: 'alerts' }
  if (path.startsWith('/monitor')) return { app: 'monitor', module: 'center' }
  if (path.startsWith('/system')) {
    const map = { '/system/users': 'users', '/system/roles': 'roles', '/system/depts': 'depts', '/system/menus': 'menus', '/system/settings': 'settings', '/system/files': 'fileCenter', '/system/task-center': 'taskCenter' }
    return { app: 'system', module: map[path] || 'users' }
  }
  if (path.startsWith('/project/landing-tasks')) return { app: 'project', module: 'landingTasks' }
  if (path.startsWith('/ledger')) return { app: 'project', module: 'ledger' }
  if (path.startsWith('/budget')) return { app: 'project', module: 'budget' }
  if (path.startsWith('/work-items') || path.startsWith('/tasks') || path.startsWith('/task')) return { app: 'project', module: 'workitems' }
  if (path.startsWith('/projects') || path.startsWith('/project')) return { app: 'project', module: 'projects' }
  if (path.startsWith('/apply/flow')) return { app: 'apply', module: 'flow' }
  if (path.startsWith('/apply/outbox') || path.startsWith('/apply/notify-outbox')) return { app: 'apply', module: 'outbox' }
  if (path.startsWith('/apply/dispatch-tasks')) return { app: 'apply', module: 'dispatch' }
  if (path.startsWith('/apply')) return { app: 'apply', module: tab === 'todo' ? 'todo' : 'my' }
  if (path.startsWith('/notify')) return { app: 'notify', module: 'all' }
  if (path.startsWith('/profile')) return { app: 'workbench', module: 'overview' }
  return { app: 'workbench', module: 'overview' }
}

export const getApp = (key) => APPS.find((a) => a.key === key) || APPS[0]