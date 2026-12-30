/**
 * 真实后端兼容层。
 *
 * 前端页面是按 mock 契约写的，后端 DTO 的字段名、分页结构、状态枚举与 mock 有差异。
 * 这一层只做「请求参数翻译 + 响应结构映射」，不改变页面展示逻辑，也不在组件里堆 if。
 * 所有后端字段到页面字段的转换都集中在下面的 mapXxx 函数里，新增接口时按同样方式补一个分支。
 */

const num = (v, fallback = 0) => (v === null || v === undefined || v === '' ? fallback : Number(v))

const STATUS_IN = { draft: 'DRAFT', pending: 'PENDING', approved: 'APPROVED', rejected: 'REJECTED' }
const STATUS_OUT = {
  DRAFT: { status: 'draft', statusName: '草稿' },
  PENDING: { status: 'pending', statusName: '审批中' },
  APPROVED: { status: 'approved', statusName: '已通过' },
  REJECTED: { status: 'rejected', statusName: '已驳回' },
}

const NOTIFY_TYPE = {
  TASK_NEAR: { type: 'deadline', typeName: '任务临期（历史）' },
  TASK_OVERDUE: { type: 'overdue', typeName: '任务逾期（历史）' },
  MATERIAL_MID: { type: 'milestone', typeName: '中期材料' },
  MATERIAL_FINISH: { type: 'milestone', typeName: '结项材料' },
  APPLY_TODO: { type: 'audit', typeName: '审批待办' },
  SYSTEM: { type: 'system', typeName: '系统通知' },
}

const ok = (data, msg = '操作成功') => ({ code: 200, msg, data })

/** 请求侧：把页面参数翻译成后端能识别的参数 */
export function adaptRequest({ url, params, data }) {
  const path = String(url || '').split('?')[0]
  let p = params ? { ...params } : params
  let d = data ? { ...data } : data

  // 申报筛选前端传小写枚举，后端按大写匹配
  if (path.startsWith('/workflow/apply/') && p?.status) {
    p.status = STATUS_IN[String(p.status).toLowerCase()] || p.status
  }

  // 文件列表后端按 id 查，页面统一传 projectId
  if (path === '/project/file/list' && d && !d.id) {
    d.id = d.projectId
  }

  return { params: p, data: d }
}

/** 响应侧：把后端结构翻译成 mock 契约 */
export async function adaptResponse({ url, payload }) {
  const path = String(url || '').split('?')[0]

  if (path === '/auth/login') {
    const token = payload?.token || payload?.data?.token || payload?.access_token
    return ok({ access_token: token, token, expires_in: 7200 }, payload?.msg)
  }

  if (path === '/system/user/getInfo') {
    const user = payload?.user
      ? { ...payload.user, deptName: payload.user.deptName || payload.user.dept?.deptName || '' }
      : null
    return ok({ user, roles: payload?.roles || [], permissions: payload?.permissions || [] })
  }

  if (path === '/system/user/profile') {
    return ok(payload?.data || payload?.user || payload)
  }

  if (path === '/project/list') {
    const raw = payload?.data || {}
    return ok({ total: num(raw.total), list: (raw.list || []).map(mapProject) })
  }

  if (path === '/project/statistics') {
    const s = payload?.data || {}
    return ok({
      ...s,
      projectNum: num(s.projectNum),
      taskNum: num(s.taskNum),
      todayTaskNum: num(s.todayTaskNum),
      overdueProjectNum: num(s.overdueProjectNum),
      dueSoonProjectNum: num(s.dueSoonProjectNum),
    })
  }

  if (path === '/project/stage-counts') {
    const s = payload?.data || {}
    return ok({
      all: num(s.all),
      doing: num(s.doing),
      finished: num(s.finished),
      terminated: num(s.terminated),
    })
  }

  if (path === '/project/task/type-counts') {
    const s = payload?.data || {}
    return ok({
      total: num(s.total),
      REQUIREMENT: num(s.REQUIREMENT),
      TASK: num(s.TASK),
      BUG: num(s.BUG),
    })
  }

  if (path === '/project/detail') {
    return ok(mapProjectDetail(payload?.data || {}))
  }

  if (path === '/project/stage/list') {
    return ok((payload?.data || []).map((s) => ({
      ...s,
      orderNum: s.orderNum ?? s.stageCode,
      taskCount: num(s.taskCount),
    })))
  }

  if (path === '/project/member/list') {
    const raw = payload?.data || {}
    return ok({
      total: num(raw.total),
      list: (raw.list || []).map((m, i) => ({
        ...m,
        roleName: i === 0 ? '项目负责人' : i <= 2 ? '核心成员' : '成员',
        taskCount: num(m.taskCount),
      })),
    })
  }

  if (path === '/project/file/list') {
    const raw = payload?.data || {}
    return ok({
      total: num(raw.total),
      list: (raw.list || []).map((f) => ({
        fileId: f.projectFileId || f.fileId || f.id,
        fileName: f.fileName,
        size: num(f.sizeBytes) || num(f.fileSize) * 1024,
        sizeBytes: num(f.sizeBytes) || num(f.fileSize) * 1024,
        version: num(f.version, 1),
        groupId: f.groupId,
        category: f.category || f.bizType,
        bizType: f.bizTypeName || f.bizType || '过程材料',
        uploader: f.uploaderName || f.uploader || f.nickName || f.createBy || '未知用户',
        createdAt: f.createdTime || f.createdAt,
        fileUrl: f.fileUrl || '',
        projectFileId: f.projectFileId || f.fileId || f.id,
        isLatest: f.isLatest,
        // 文件中心登记状态：0 待登记 / 1 已登记 / 2 失败
        registerStatus: f.registerStatus ?? 1,
        registerError: f.registerError || '',
      })),
    })
  }

  if (path === '/project/log/list') {
    const raw = payload?.data || {}
    return ok({
      total: num(raw.total),
      list: (raw.list || []).map((l) => {
        const content = l.remark || l.content || l.operationContent || ''
        const taskName = l.taskName || l.fileName || ''
        return {
          ...l,
          id: l.projectLogId || l.id,
          operator: l.nickName || l.userName || l.createByName,
          action: content,
          target: taskName && !content.includes(taskName) ? taskName : '',
          // remark/content 通常是同一句完整描述，不能同时作为 action 和 detail 渲染。
          detail: l.detail && l.detail !== content ? l.detail : '',
          createdAt: l.createdTime || l.createdAt || l.createTime,
        }
      }),
    })
  }

  if (path === '/project/task/list') {
    const raw = payload?.data
    const list = Array.isArray(raw) ? raw : raw?.list || []
    return ok({ total: Array.isArray(raw) ? list.length : num(raw?.total), list: list.map(mapTask) })
  }

  if (path === '/project/task/detail') {
    return ok(mapTask(payload?.data || {}))
  }

  if (path === '/project/task/log/list') {
    const raw = payload?.data
    const list = Array.isArray(raw) ? raw : raw?.list || []
    return ok({
      total: Array.isArray(raw) ? list.length : num(raw?.total),
      list: list.map((l) => ({
        ...l,
        operator: l.nickName || l.userName || l.createdBy,
        action: l.logType === 3 ? l.content || l.remark : l.remark || l.content,
        createdAt: l.createdTime,
      })),
    })
  }

  if (path === '/project/notify/page') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map(mapNotify),
    })
  }

  if (path === '/project/notify/stats') {
    const s = payload?.data || {}
    return ok({
      todayNew: num(s.todayNew),
      unhandled: num(s.overdueUnhandled),
      weekHandled: num(s.weekHandled),
      total: num(s.todayNew) + num(s.overdueUnhandled),
    })
  }

  if (path === '/project/ledger/page') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map(mapLedger),
    })
  }

  if (path === '/project/ledger/stats') {
    const s = payload?.data || {}
    const rate = s.executeRate === null || s.executeRate === undefined || s.executeRate === '' ? null : Number(s.executeRate)
    return ok({
      total: num(s.total),
      doing: num(s.doing),
      finished: num(s.finished),
      terminated: num(s.terminated),
      overallProgress: num(s.overallProgress),
      budgetTotal: num(s.budgetTotal),
      spentTotal: num(s.spentTotal),
      executeRate: rate,
      overBudgetCount: num(s.overBudgetCount),
    })
  }

  if (path === '/project/expense/overview') {
    const s = payload?.data || {}
    const rate = s.executeRate === null || s.executeRate === undefined || s.executeRate === '' ? null : Number(s.executeRate)
    return ok({
      projectCount: num(s.projectCount),
      budgetTotal: num(s.budgetTotal),
      spentTotal: num(s.spentTotal),
      remainTotal: num(s.remainTotal),
      executeRate: rate,
      overBudgetCount: num(s.overBudgetCount),
    })
  }

  if (path === '/project/expense/page-by-project') {
    const raw = payload || {}
    const rows = raw.rows || raw.list || payload?.data?.rows || payload?.data?.list || []
    return ok({
      total: num(raw.total ?? payload?.data?.total),
      list: rows.map(mapBudgetProject),
    })
  }

  // 测试管理：列表接口把 rows 收进 list；计划详情把 plan / cases 合成一个对象
  if (path.startsWith('/project/test/') && path.endsWith('/page')) {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: raw.rows || raw.list || [],
    })
  }

  if (path.startsWith('/project/test/plan/detail/')) {
    // 新接口把 { plan, cases, reports, config } 放在 data 里
    const raw = payload?.data || payload || {}
    return ok({ ...raw, plan: raw.plan || {}, cases: raw.cases || [] })
  }

  
  if (path === '/project/expense/page') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map((e) => ({
        ...e,
        amount: num(e.amount),
      })),
    })
  }

  if (path.startsWith('/project/ledger/detail/')) {
    return ok(mapLedgerDetail(payload?.data || {}))
  }

  // 申报详情：新单据为 32 位十六进制 id，历史迁移单据为 a-YYYY-NNNN，避免误匹配 /page、/save 等动作路径
  if (/^\/workflow\/apply\/(?:[a-f0-9]{32}|a-\d{4}-\d{4})$/.test(path)) {
    const d = mapApply(payload?.data || {})
    return ok({ ...d, submittedAt: d.submittedTime, rejectReason: d.lastComment, timeline: [] })
  }

  if (path === '/workflow/apply/page' || path === '/workflow/apply/todo') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map(mapApply),
    })
  }

  if (path === '/workflow/landing/dispatch/page') {
    // 投递任务分页：后端返回 TableDataInfo，顶层 rows/total
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map(mapDispatchRow),
    })
  }

  if (path === '/project/landing/task/page') {
    // 落地任务分页：后端返回 TableDataInfo，顶层 rows/total
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map(mapLandingTaskRow),
    })
  }

  if (path.startsWith('/workflow/apply/') && path.endsWith('/timeline')) {
    return ok((payload?.data || []).map((t) => ({
      ...t,
      nodeName: t.nodeName || t.currentNodeName,
      operator: t.operator || t.approverName,
      action: t.action || t.statusLabel,
      // 后端 status：0 待处理 / 1 已通过 / 2 已驳回 / 3 已取消 / 5 等待中 / 6 未开始
      status: t.status,
      result: t.result ?? t.status,
      statusLabel: t.statusLabel,
      nodeStatus: t.nodeStatus || null,
      nodeStatusLabel: t.nodeStatusLabel || null,
      multiMode: t.multiMode ?? null,
      approverOrder: t.approverOrder ?? null,
      time: t.time || t.handleTime || t.createdTime || t.createdAt,
      comment: t.comment,
      createdAt: t.createdTime || t.createdAt,
    })))
  }

  if (path === '/workflow/approval-flow/list') {
    return ok((payload?.data || []).map(mapApprovalType))
  }

  if (path === '/workflow/approval-flow/enabled') {
    return ok((payload?.data || []).map((t) => ({
      typeCode: t.flowKey,
      typeName: t.flowName,
      flowKey: t.flowKey,
      flowName: t.flowName,
      formSchema: t.formSchema || [],
      builtIn: num(t.builtIn),
      postAction: t.postAction || 'NONE',
    })))
  }

  if (path === '/workflow/approval-flow/user-options') {
    return ok(
      (payload?.data || []).map((u) => ({
        userId: Number(u.userId),
        userName: u.userName || '',
        nickName: u.nickName || u.userName || `用户#${u.userId}`,
        deptId: u.deptId ?? null,
        deptName: u.deptName || '',
        roleKeys: Array.isArray(u.roleKeys) ? u.roleKeys : [],
      }))
    )
  }

  if (path === '/workflow/approval-flow') {
    const t = payload?.data || {}
    return ok({
      ...mapApprovalType(t),
      nodes: (t.nodes || []).map(mapApprovalFlowNode),
    })
  }

  if (path === '/workflow/notify/outbox/page') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map((o) => ({
        ...o,
        status: num(o.status),
        createdAt: o.createdTime || o.createdAt,
        sentAt: o.sentTime || o.sentAt,
        error: o.errorMsg || o.error || '',
      })),
    })
  }

  if (path === '/system/user/list') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map((u) => ({
        ...u,
        deptName: u.deptName || u.dept?.deptName || '',
        roleNames: (u.roles || []).map((r) => r.roleName).join('、'),
        createdAt: u.createTime || u.createdAt,
      })),
    })
  }

  if (path === '/system/role/list') {
    const raw = payload || {}
    return ok({
      total: num(raw.total),
      list: (raw.rows || raw.list || []).map((r) => ({ ...r, createdAt: r.createTime || r.createdAt })),
    })
  }

  if (path === '/system/menu/list') {
    const raw = payload || {}
    // 后端该接口直接返回 AjaxResult<List<SysMenu>>，rows 在 data 里
    const list = Array.isArray(raw.data) ? raw.data : raw.rows || raw.list || []
    return ok({ total: num(raw.total) || list.length, list })
  }

  // 其余接口保持后端原结构
  return payload
}

function mapProject(r) {
  return {
    ...r,
    projectId: r.projectId || r.id,
    projectCode: r.projectCode || r.prefix,
    runStage: num(r.runStage),
    runStageName: r.runStageName || '',
    status: num(r.status),
    projectProcess: num(r.projectProcess),
    taskCount: num(r.taskCount),
    finishRate: num(r.finishRate),
    leaderName: r.leaderName || r.nickName || '',
    collegeId: r.collegeId ?? '',
    nickName: r.nickName || r.leaderName || '',
    applyNo: r.applyNo || '',
    collegeName: r.collegeName || '',
    collected: !!r.collected,
    overdue: !!r.overdue,
  }
}

function mapProjectDetail(r) {
  return {
    ...mapProject(r),
    description: r.description || '',
    closeBeginTime: r.closeBeginTime,
    closeEndTime: r.closeEndTime,
    createdTime: r.createdTime,
    stages: (r.stages || []).map((s) => ({
      ...s,
      stageId: s.stageId || s.id,
      orderNum: s.orderNum ?? s.stageCode,
      taskCount: num(s.taskCount),
    })),
  }
}

function mapTask(r) {
  const rawStatus = num(r.status)
  const rawProcess = num(r.taskProcess)
  // 历史 status=3（已逾期）已下线：按进度回退为进行中/未开始，仅做兼容展示
  const status = rawStatus === 3 ? (rawProcess > 0 ? 1 : 0) : rawStatus
  // 状态与进度必须一致：已完成固定 100%，进行中最高 99%，避免列表出现“已完成 0%”
  const taskProcess = status === 2 ? 100 : rawProcess >= 100 ? 99 : rawProcess
  return {
    ...r,
    taskId: r.taskId || r.id,
    projectId: r.projectId || '',
    status,
    statusName: rawStatus === 3 ? '' : r.statusName || ['未开始', '进行中', '已完成', '', '待认领'][status] || '',
    taskPriority: num(r.taskPriority),
    taskProcess,
    executor: r.executor || r.nickName || '',
    workItemType: r.workItemType || 'TASK',
    workItemTypeName: r.workItemTypeName || { REQUIREMENT: '需求', BUG: '缺陷' }[r.workItemType] || '任务',
    identifier: r.identifier || '',
    taskPid: r.taskPid || '',
    createdBy: r.createdBy || '',
    createdByName: r.createdByName || r.createdBy || '',
  }
}

function mapNotify(n) {
  const type = NOTIFY_TYPE[n.notifyType] || { type: 'system', typeName: n.notifyTypeName || '系统通知' }
  return {
    ...n,
    type: type.type,
    typeName: type.typeName,
    level: num(n.notifyLevel, 1),
    read: num(n.readStatus) === 1,
    handled: num(n.handleStatus) === 1,
    createdAt: n.createdTime || n.createdAt,
  }
}

function mapBudgetProject(r) {
  const rate = r.executeRate === null || r.executeRate === undefined || r.executeRate === '' ? null : Number(r.executeRate)
  return {
    ...r,
    budget: num(r.budget),
    spent: num(r.spent),
    remain: num(r.remain),
    executeRate: rate,
    overBudget: !!r.overBudget,
  }
}

function mapLedger(r) {
  const rate = r.executeRate === null || r.executeRate === undefined || r.executeRate === '' ? null : Number(r.executeRate)
  return {
    ...r,
    projectProcess: num(r.progress ?? r.projectProcess),
    progress: num(r.progress ?? r.projectProcess),
    budget: num(r.budget),
    spent: num(r.spent),
    executeRate: rate,
    workItemTotal: num(r.workItemTotal),
    workItemDone: num(r.workItemDone),
    runStage: num(r.runStage, 1),
    // 列表/详情统一成页面用的起止时间（台账接口返回 beginTime / endTime）
    closeBeginTime: r.beginTime || r.closeBeginTime,
    closeEndTime: r.endTime || r.planFinishTime || r.closeEndTime,
  }
}

function mapLedgerDetail(r) {
  return mapLedger(r)
}

function mapApprovalFlowNode(n) {
  const rawIds = Array.isArray(n.approverIds)
    ? n.approverIds
    : String(n.approverIds || '')
        .split(',')
        .map((v) => v.trim())
        .filter(Boolean)
  return {
    ...n,
    id: n.id === null || n.id === undefined ? null : Number(n.id),
    seq: num(n.seq),
    approverType: num(n.approverType, 1),
    roleKey: n.roleKey || '',
    roleName: n.roleName || '',
    roleUserCount:
      n.roleUserCount === null || n.roleUserCount === undefined ? null : num(n.roleUserCount),
    approverIds: rawIds.map(Number).filter((v) => Number.isFinite(v) && v > 0),
    approvers: (n.approvers || []).map((a) => ({
      ...a,
      userId: Number(a.userId),
      userName: a.userName || '',
      nickName: a.nickName || a.userName || `用户#${a.userId}`,
      deptName: a.deptName || '',
    })),
    multiMode: num(n.multiMode, 1),
    enabled: num(n.enabled),
    remark: n.remark || '',
  }
}

function mapApprovalType(t) {
  return {
    ...t,
    typeCode: t.flowKey,
    typeName: t.flowName,
    status: num(t.status),
    builtIn: num(t.builtIn),
    formSchema: t.formSchema || [],
    postAction: t.postAction || 'NONE',
    postConfig: t.postConfig || null,
    pendingCount: num(t.pendingCount),
    applyCount: num(t.applyCount),
    updatedTime: t.updatedTime || t.createdTime,
    createdAt: t.updatedTime || t.createdTime,
  }
}

const APPLY_TYPE_NAME = {
  PROJECT_APPLY: '项目申报',
  BUDGET_APPLY: '预算申报',
}

const POST_ACTION_NAME = {
  CREATE_PROJECT: '立项',
  UPDATE_PROJECT_BUDGET: '累加项目预算',
}

const DISPATCH_STATUS_NAME = {
  0: '待投递',
  1: '已接收',
  2: '投递失败待人工',
}

const LANDING_TASK_STATUS_NAME = {
  0: '待处理',
  1: '成功',
  2: '失败转人工',
}

function mapDispatchRow(r) {
  const status = num(r.status)
  return {
    ...r,
    typeCode: r.typeCode || '',
    typeName: r.typeName || APPLY_TYPE_NAME[r.typeCode] || r.typeCode || '—',
    title: r.title || '—',
    postAction: r.postAction || '',
    actionLabel: r.actionLabel || POST_ACTION_NAME[r.postAction] || r.postAction || '—',
    status,
    statusLabel: DISPATCH_STATUS_NAME[status] || '—',
    retryCount: num(r.retryCount),
    lastError: r.lastError || '',
    nextTime: r.nextTime || null,
    createdTime: r.createdTime || null,
    deliveredTime: r.deliveredTime || null,
  }
}

function mapLandingTaskRow(r) {
  const status = num(r.status)
  return {
    ...r,
    typeCode: r.typeCode || '',
    typeName: r.typeName || APPLY_TYPE_NAME[r.typeCode] || r.typeCode || '—',
    title: r.title || '—',
    postAction: r.postAction || '',
    actionLabel: r.actionLabel || POST_ACTION_NAME[r.postAction] || r.postAction || '—',
    status,
    statusLabel: LANDING_TASK_STATUS_NAME[status] || '—',
    retryCount: num(r.retryCount),
    lastError: r.lastError || '',
    nextTime: r.nextTime || null,
    projectId: r.projectId || '',
    projectName: r.projectName || '',
    createdTime: r.createdTime || null,
    finishedTime: r.finishedTime || null,
  }
}

function mapApply(a) {
  const st = STATUS_OUT[a.status] || STATUS_OUT.DRAFT
  // 待办接口返回当前节点名称 nodeName；普通列表用 currentNodeName
  const flowNodeName = a.nodeName || a.currentNodeName
  const nodeName = a.status === 'PENDING' ? (flowNodeName || st.statusName) : st.statusName
  const typeCode = a.typeCode || 'PROJECT_APPLY'
  const typeName = a.typeName
    || (typeCode === 'PROJECT_APPLY' ? '项目申报' : typeCode === 'BUDGET_APPLY' ? '预算申报' : typeCode)
  const bizProjectName = a.bizProjectName || a.relatedProjectName || ''
  const title = a.title || a.projectName || bizProjectName || typeName
  return {
    ...a,
    ...st,
    typeCode,
    typeName,
    title,
    bizProjectName,
    relatedProjectName: bizProjectName,
    formData: a.formData || {},
    formSchemaSnapshot: a.formSchemaSnapshot || '',
    postAction: a.postAction || '',
    budgetAdjust: a.budgetAdjust || null,
    nodeName,
    currentNodeName: a.currentNodeName || flowNodeName,
    applicantName: a.leaderName || a.createdBy || '',
    createdAt: a.createdTime || a.createdAt,
    arriveAt: a.arriveAt || a.submittedTime || a.createdTime,
    myTaskId: a.myTaskId || null,
    multiMode: a.multiMode ?? null,
    canApprove: a.canApprove === true,
    myTaskStatus: a.myTaskStatus ?? null,
  }
}
