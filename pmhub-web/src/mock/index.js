import * as db from './data'

const ok = (data = null) => ({ code: 200, msg: '操作成功', data })
const page = (list, { pageNum = 1, pageSize = 10 } = {}) => ({
  total: list.length,
  list: list.slice((pageNum - 1) * pageSize, pageNum * pageSize),
  pageNum: Number(pageNum),
  pageSize: Number(pageSize),
})

const pick = (p) => p || {}

function filterProjects({ keyword = '', runStage, status, type }) {
  let list = db.projects
  if (type === 'collect') list = list.filter((p) => p.collected)
  if (type === 'recycle') list = []
  if (runStage !== undefined && runStage !== null && runStage !== '') {
    list = list.filter((p) => String(p.runStage) === String(runStage))
  }
  if (status !== undefined && status !== null && status !== '') {
    list = list.filter((p) => String(p.status) === String(status))
  }
  if (keyword) {
    const k = keyword.trim().toLowerCase()
    list = list.filter(
      (p) =>
        p.projectName.toLowerCase().includes(k) ||
        p.projectCode.toLowerCase().includes(k) ||
        (p.applyNo || '').toLowerCase().includes(k)
    )
  }
  return list
}

function filterTasks({ keyword = '', status, taskPriority, projectId, executeStatus }) {
  let list = db.tasks
  if (projectId) list = list.filter((t) => t.projectId === projectId)
  if (status !== undefined && status !== null && status !== '') {
    list = list.filter((t) => String(t.status) === String(status))
  }
  if (executeStatus !== undefined && executeStatus !== null && executeStatus !== '') {
    list = list.filter((t) => String(t.executeStatus) === String(executeStatus))
  }
  if (taskPriority !== undefined && taskPriority !== null && taskPriority !== '') {
    list = list.filter((t) => String(t.taskPriority) === String(taskPriority))
  }
  if (keyword) {
    const k = keyword.toLowerCase()
    list = list.filter((t) => t.taskName.toLowerCase().includes(k))
  }
  return list
}

function filterApplies({ keyword = '', status, type }) {
  let list = db.applies
  if (type === 'todo') list = db.todos
  if (status) list = list.filter((a) => a.status === status)
  if (keyword) {
    const k = keyword.toLowerCase()
    list = list.filter(
      (a) => a.projectName.toLowerCase().includes(k) || (a.applyNo || '').toLowerCase().includes(k)
    )
  }
  return list
}

/** 模拟接口路由器：url + method 精确/前缀匹配 */
export async function mockRequest({ url, method = 'GET', params, data }) {
  const m = method.toUpperCase()

  // ── 认证 ──────────────────────────────────────────────
  if (url === '/auth/login' && m === 'POST') {
    return ok({ access_token: 'mock-token-pmhub', expires_in: 7200 })
  }
  if (url === '/auth/logout') return ok()
  if (url === '/system/user/getInfo') {
    return ok({
      user: db.currentUser,
      roles: db.currentUser.roles,
      permissions: db.currentUser.permissions,
    })
  }
  if (url === '/system/user/profile') {
    return ok({ ...db.currentUser, roleGroup: '超级管理员' })
  }
  if (url === '/system/menu/getRouters') return ok([])

  // ── 项目 ──────────────────────────────────────────────
  if (url === '/project/list' && m === 'POST') {
    return ok(page(filterProjects(pick(data)), pick(data)))
  }
  if (url === '/project/detail' && m === 'POST') {
    const id = pick(data).projectId
    const project = db.projects.find((p) => p.projectId === id) || db.projects[0]
    return ok({
      ...project,
      stages: db.stages,
      members: db.members,
      taskTotal: 24,
      taskDone: 16,
      taskOverdue: 2,
      fileTotal: db.files.length,
    })
  }
  if (url === '/project/statistics') {
    return ok({
      projectNum: db.projects.length,
      taskNum: db.tasks.length,
      todayTaskNum: 4,
      overdueTaskNum: 2,
      projectRankVOList: db.projects.slice(0, 5).map((p) => ({
        projectName: p.projectName,
        projectProcess: p.projectProcess,
      })),
      taskStatisticsVOList: [
        { name: '未开始', value: 2 },
        { name: '进行中', value: 4 },
        { name: '已完成', value: 1 },
        { name: '已逾期', value: 1 },
      ],
    })
  }
  if (url === '/project/select') return ok(db.projects.slice(0, 3))
  if (url === '/project/doing') return ok(db.projects.filter((p) => p.runStage === 1))
  if (url === '/project/stage/list') return ok(db.stages)
  if (url === '/project/member/list') return ok(page(db.members, pick(data)))
  if (url === '/project/queryUserList') {
    const k = (pick(data).keyword || '').toLowerCase()
    return ok(db.users.filter((u) => !k || u.nickName.toLowerCase().includes(k)).slice(0, 8).map((u) => ({ ...u, checked: false })))
  }
  if (url === '/project/log/list') return ok(page(db.projectLogs, pick(data)))
  if (url === '/project/file/list') return ok(page(db.files, pick(data)))
  if (url === '/project/task/situation') {
    return ok({ total: 24, done: 16, doing: 6, todo: 2, overdue: 2 })
  }
  if (url === '/project/task/burnDownChart') {
    return ok([
      { date: '11-01', remaining: 24, ideal: 24 },
      { date: '11-05', remaining: 21, ideal: 20 },
      { date: '11-10', remaining: 19, ideal: 16 },
      { date: '11-15', remaining: 14, ideal: 12 },
      { date: '11-20', remaining: 12, ideal: 8 },
      { date: '11-25', remaining: 8, ideal: 4 },
    ])
  }

  // ── 任务 ──────────────────────────────────────────────
  if (url === '/project/task/list' && m === 'POST') {
    const d = pick(data)
    // 传了 projectId 视为项目内任务，不带分页
    if (d.projectId && d.pageSize === undefined) {
      return ok(filterTasks(d))
    }
    return ok(page(filterTasks(d), d))
  }
  if (url === '/project/task/detail') {
    const id = pick(data).taskId
    return ok(db.tasks.find((t) => t.taskId === id) || db.tasks[0])
  }
  if (url === '/project/task/queryChildTask') return ok([])
  if (url === '/project/task/queryExecutorList') {
    return ok(db.members.map((u) => ({ label: u.nickName, value: u.userId })))
  }
  if (url === '/project/task/log/list') {
    return ok([
      { id: 'tl1', operator: '陈昊', action: '更新进度', detail: '55% → 70%', createdAt: '2026-11-25 18:20:00' },
      { id: 'tl2', operator: '周雨薇', action: '添加了评论', detail: '评测集按 6 类资源分组，先跑基线。', createdAt: '2026-11-24 10:00:00' },
    ])
  }
  if (url === '/project/task/queryUserList') return ok(db.members)

  // ── 申报审批 ──────────────────────────────────────────
  if (url === '/workflow/apply/page') {
    return ok(page(filterApplies(params || {}), params || {}))
  }
  if (url === '/workflow/apply/todo') {
    return ok(page(filterApplies({ ...(params || {}), type: 'todo' }), params || {}))
  }
  if (url === '/workflow/apply/todo-count') return ok(2)
  if (url === '/workflow/apply/dashboard') {
    return ok({
      total: db.applies.length,
      pending: db.applies.filter((a) => a.status === 'pending').length,
      approved: db.applies.filter((a) => a.status === 'approved').length,
      rejected: db.applies.filter((a) => a.status === 'rejected').length,
      todoCount: db.todos.length,
      budget: 128000,
      recent: db.applies.slice(0, 5),
    })
  }
  if (/^\/workflow\/apply\/[^/]+$/.test(url) && m === 'GET') {
    const id = url.split('/').pop()
    const found = db.applies.find((a) => a.id === id)
    return ok({ ...(found || db.applies[0]), timeline: db.timeline, attachments: db.files.slice(0, 2) })
  }
  if (/^\/workflow\/apply\/[^/]+\/timeline$/.test(url)) return ok(db.timeline)

  // ── 台账 ──────────────────────────────────────────────
  if (url === '/project/ledger/page') {
    const p = params || {}
    let list = db.ledger
    if (p.keyword) list = list.filter((x) => x.projectName.includes(p.keyword))
    if (p.runStage) list = list.filter((x) => String(x.runStage) === String(p.runStage))
    return ok(page(list, p))
  }
  if (url === '/project/ledger/stats') {
    return ok({
      total: db.ledger.length,
      doing: db.ledger.filter((p) => p.runStage === 1).length,
      midPassed: db.ledger.filter((p) => p.runStage === 2).length,
      finished: db.ledger.filter((p) => p.runStage === 3).length,
      terminated: db.ledger.filter((p) => p.runStage === 9).length,
      budgetTotal: 172000,
      budgetUsed: 83200,
      milestonePending: 3,
      terminatePending: 1,
    })
  }
  if (/^\/project\/ledger\/detail\/[^/]+$/.test(url)) {
    const id = url.split('/').pop()
    const found = db.ledger.find((p) => p.projectId === id) || db.ledger[0]
    return ok({
      ...found,
      milestones: [
        { name: '中期检查', status: '已通过', submittedAt: '2026-11-20 10:30:00', auditor: '张主管', comment: '材料齐全，同意通过。' },
        { name: '结项验收', status: '未开始', submittedAt: '', auditor: '', comment: '' },
      ],
      files: db.files,
      members: db.members,
    })
  }

  // ── 提醒 ──────────────────────────────────────────────
  if (url === '/project/notify/page') {
    const d = pick(data)
    let list = db.notifications
    if (d.type) list = list.filter((n) => n.type === d.type)
    if (d.unreadOnly) list = list.filter((n) => !n.read)
    return ok(page(list, d))
  }
  if (url === '/project/notify/stats') {
    return ok({
      total: db.notifications.length,
      unread: db.notifications.filter((n) => !n.read).length,
      unhandled: db.notifications.filter((n) => !n.handled).length,
    })
  }
  if (url === '/project/notify/read') {
    const ids = pick(data).ids || []
    db.notifications.forEach((n) => ids.includes(n.id) && (n.read = true))
    return ok()
  }
  if (url === '/project/notify/handle') {
    const ids = pick(data).ids || []
    db.notifications.forEach((n) => ids.includes(n.id) && ((n.handled = true), (n.read = true)))
    return ok()
  }

  // ── 系统管理 ──────────────────────────────────────────
  if (url === '/system/user/list') {
    const p = params || {}
    let list = db.users
    if (p.keyword) {
      const k = p.keyword
      list = list.filter((u) => u.userName.includes(k) || u.nickName.includes(k) || u.phonenumber.includes(k))
    }
    return ok({ rows: page(list, p).list, total: list.length })
  }
  if (url === '/system/role/list') {
    return ok({ rows: db.roles, total: db.roles.length })
  }
  if (url === '/system/dept/treelist' || url === '/system/dept/list') {
    return ok(db.depts)
  }
  if (url === '/system/menu/list') return ok([])
  if (url === '/system/dict/type/list') return ok({ rows: [], total: 0 })
  if (url === '/system/notice/list') return ok({ rows: [], total: 0 })

  // ── 审批流配置 / 发件箱 ───────────────────────────────
  if (url === '/workflow/approval-flow' && m === 'GET') {
    return ok(db.approvalFlow)
  }
  if (url === '/workflow/approval-flow/active') {
    return ok(db.approvalFlow.nodes.filter((n) => n.enabled === 0))
  }
  if (url === '/workflow/approval-flow/save' && m === 'POST') {
    const d = pick(data)
    db.approvalFlow.flowName = d.flowName || db.approvalFlow.flowName
    db.approvalFlow.remark = d.remark ?? db.approvalFlow.remark
    if (Array.isArray(d.nodes)) {
      db.approvalFlow.nodes = d.nodes.map((n, i) => ({ ...n, seq: i + 1, id: n.id || 100 + i }))
    }
    return ok(true)
  }
  if (url === '/system/role/optionselect') {
    return ok(db.roles.map((r) => ({ label: r.roleName, value: r.roleKey })))
  }

  if (url === '/workflow/notify/outbox/page') {
    const p = params || {}
    let list = db.outbox
    if (p.status !== undefined && p.status !== null && p.status !== '') {
      list = list.filter((r) => String(r.status) === String(p.status))
    }
    if (p.channel) list = list.filter((r) => r.channel === p.channel)
    if (p.bizType) list = list.filter((r) => r.bizType === p.bizType)
    if (p.keyword) {
      const k = p.keyword.trim().toLowerCase()
      list = list.filter(
        (r) =>
          (r.title || '').toLowerCase().includes(k) ||
          (r.receiverName || '').toLowerCase().includes(k) ||
          (r.receiverAddr || '').toLowerCase().includes(k) ||
          (r.msgKey || '').toLowerCase().includes(k)
      )
    }
    return ok(page(list, p))
  }
  if (/^\/workflow\/notify\/outbox\/\d+\/resend$/.test(url) && m === 'POST') {
    const id = Number(url.split('/')[4])
    const row = db.outbox.find((r) => r.id === id)
    if (row) {
      row.retryCount = 0
      row.status = row.channel === 'EMAIL' || row.channel === 'WECOM' || row.channel === 'LOG' ? 1 : 2
      row.errorMsg = ''
      row.sentTime = '2026-11-26 14:20:00'
      row.nextTime = '2026-11-26 14:20:00'
      row.updatedTime = '2026-11-26 14:20:00'
    }
    return ok(true)
  }

  // 其余写操作一律成功
  return ok()
}
