import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  ChevronLeft,
  CheckCircle2,
  XCircle,
  FileText,
  Download,
  Send,
  Undo2,
  Pencil,
  Trash2,
} from 'lucide-react'
import {
  Page,
  Button,
  Tag,
  ApprovalStatus,
  Section,
  Empty,
  Loading,
  Modal,
  ConfirmModal,
  Textarea,
  Field,
  toast,
} from '@/ui'
import {
  applyDetailApi,
  applyTimelineApi,
  applyApproveApi,
  applyRejectApi,
  applyWithdrawApi,
  applySubmitApi,
  applyDeleteApi,
  applyFileListApi,
  applyFileDownloadApi,
  retryApplyFileRegisterApi,
} from '@/api/task'
import { userListApi } from '@/api/system'
import { approvalDeptOptionsApi } from '@/api/apply'
import { useAuthStore } from '@/store/auth'
import { downloadFromApi } from '@/lib/download'
import { fmtDateTime, fileSize } from '@/lib/format'
import ApprovalTimeline from '@/components/apply/ApprovalTimeline'
import { cn } from '@/lib/cn'

const mapFiles = (files = []) =>
  files.map((f) => ({
    fileId: f.id,
    fileName: f.fileName,
    fieldKey: f.fieldKey || '',
    size: Number(f.sizeBytes ?? f.fileSize) || 0,
    uploaderName: f.uploaderName,
    bizType: f.extension || '附件',
    url: '',
    // 文件中心登记状态：0 待登记 / 1 已登记 / 2 失败
    registerStatus: f.registerStatus ?? 1,
    registerError: f.registerError || '',
  }))

/** 后端 formSchemaSnapshot 是 JSON 字符串，兼容少量已直接返回数组的场景 */
const parseSchema = (raw) => {
  if (Array.isArray(raw)) return raw
  if (!raw) return []
  try {
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

const isEmpty = (v) => v === undefined || v === null || v === '' || (Array.isArray(v) && v.length === 0)

export default function ApplyDetail() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [modal, setModal] = useState(null) // 'approve' | 'reject' | 'withdraw'
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [comment, setComment] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [users, setUsers] = useState([])
  const [depts, setDepts] = useState([])

  const loadAll = async () => {
    const [fresh, freshTimeline, freshFiles] = await Promise.all([
      applyDetailApi(id),
      applyTimelineApi(id).catch(() => []),
      applyFileListApi(id).catch(() => []),
    ])
    setData({ ...fresh, timeline: freshTimeline, attachments: mapFiles(freshFiles) })
  }

  useEffect(() => {
    setLoading(true)
    Promise.all([
      applyDetailApi(id),
      applyTimelineApi(id).catch(() => []),
      applyFileListApi(id).catch(() => []),
    ])
      .then(([d, timeline, files]) => {
        setData({ ...d, timeline, attachments: mapFiles(files) })
        // 人员字段展示需要 userId -> 姓名，提前拉一次用户目录
        if (parseSchema(d.formSchemaSnapshot).some((f) => f.type === 'user')) {
          userListApi({ pageNum: 1, pageSize: 500 })
            .then((r) => setUsers(r?.list || []))
            .catch(() => setUsers([]))
        }
        // 动态部门字段展示需要 deptId -> 部门名称
        if (parseSchema(d.formSchemaSnapshot).some((f) => f.optionSource === 'DEPT')) {
          approvalDeptOptionsApi()
            .then((list) => setDepts(Array.isArray(list) ? list : []))
            .catch(() => setDepts([]))
        }
      })
      .catch(() => setData(null))
      .finally(() => setLoading(false))
  }, [id])

  const schema = useMemo(() => parseSchema(data?.formSchemaSnapshot), [data])
  const formData = data?.formData || {}
  const userMap = useMemo(() => {
    const map = {}
    users.forEach((u) => {
      map[String(u.userId)] = u.nickName || u.userName || String(u.userId)
    })
    return map
  }, [users])
  const deptMap = useMemo(() => {
    const map = {}
    depts.forEach((d) => {
      map[String(d.deptId)] = d.deptName
    })
    return map
  }, [depts])

  if (loading) return <Page><Loading text="正在加载申报单…" /></Page>
  if (!data) return <Page><Empty text="申报单不存在或无权查看" /></Page>

  const attachments = data.attachments || []
  const uploadFields = schema.filter((f) => f.type === 'upload')
  // 没绑定 fieldKey 的历史附件归到第一个 upload 字段或通用申报材料
  const matchedFileIds = new Set()
  const attachmentGroups = uploadFields.map((field, index) => {
    const list = attachments.filter((f) => {
      if (f.fieldKey === field.key) return true
      // 旧附件没有 field_key：只有一个上传字段或字段就是 attachments 时兜底归入
      if (!f.fieldKey && (index === 0 || field.key === 'attachments')) return true
      return false
    })
    list.forEach((f) => matchedFileIds.add(f.fileId))
    return { field, files: list }
  })
  const otherFiles = attachments.filter((f) => !matchedFileIds.has(f.fileId))
  if (otherFiles.length && !attachmentGroups.length) {
    attachmentGroups.push({ field: { key: 'attachments', label: '申报材料' }, files: otherFiles })
  }

  const formatValue = (field, raw) => {
    if (isEmpty(raw)) return '—'
    switch (field.type) {
      case 'select': {
        if (field.optionSource === 'PROJECT') {
          return data.bizProjectName || formData.projectName || String(raw)
        }
        if (field.optionSource === 'DEPT') {
          // 优先使用真实部门目录名称，历史单据兜底使用后端回填的部门名称
          return deptMap[String(raw)] || data.collegeName || String(raw)
        }
        // 历史单据的部门 id 不在当前下拉选项中时，优先展示后端回填的部门名称
        if (field.key === 'collegeId' && data.collegeName) {
          return data.collegeName
        }
        const opt = (field.options || []).find((o) => String(o.value) === String(raw))
        return opt?.label || String(raw)
      }
      case 'multiSelect': {
        if (!Array.isArray(raw)) return String(raw)
        return raw
          .map((v) => (field.options || []).find((o) => String(o.value) === String(v))?.label || String(v))
          .join('、')
      }
      case 'dateRange':
        return Array.isArray(raw) ? `${raw[0] || '—'} 至 ${raw[1] || '—'}` : String(raw)
      case 'user': {
        const name = userMap[String(raw)]
        if (name) return name
        return `用户 ${raw}`
      }
      case 'number':
        if (field.key === 'amount' || field.key === 'budget') return `￥${Number(raw).toLocaleString()}`
        return String(raw)
      default:
        return String(raw)
    }
  }

  const doAction = async () => {
    setSubmitting(true)
    try {
      if (modal === 'approve') await applyApproveApi(id, { comment })
      if (modal === 'reject') await applyRejectApi(id, { comment })
      if (modal === 'withdraw') await applyWithdrawApi(id)
      toast.success(modal === 'reject' ? '已驳回，退回申请人' : modal === 'withdraw' ? '已撤回到草稿' : '已通过当前节点')
      setModal(null)
      await loadAll()
    } catch {
      /* 请求层提示 */
    } finally {
      setSubmitting(false)
    }
  }

  const doDelete = async () => {
    if (deleting) return
    setDeleting(true)
    try {
      await applyDeleteApi(id)
      toast.success('申报记录已删除')
      navigate('/apply', { replace: true })
    } catch {
      /* 请求层已提示 */
    } finally {
      setDeleting(false)
      setConfirmDelete(false)
    }
  }

  const refreshFiles = async () => {
    const files = await applyFileListApi(id).catch(() => [])
    setData((prev) => (prev ? { ...prev, attachments: mapFiles(files) } : prev))
  }

  const canApprove = data.canApprove === true
  const isDraft = data.status === 'draft'
  const isRejected = data.status === 'rejected'
  const isApplicant = (user?.userId && Number(data.leaderId) === Number(user.userId))
    || (user?.userName && data.createdBy === user.userName)
  const canEdit = isApplicant && (isDraft || isRejected)
  const displayTitle = data.title || data.projectName || data.typeName || '申报详情'
  const isBudget = data.postAction === 'UPDATE_PROJECT_BUDGET' || data.typeCode === 'BUDGET_APPLY'
  const adjust = data.budgetAdjust || null
  const money = (v) => (v === null || v === undefined || v === '' ? '—' : `￥${Number(v).toLocaleString()}`)
  const relatedProjectName = adjust?.projectName || data.bizProjectName || formData.projectName || '—'
  const budgetAmount = adjust?.amount ?? formData.amount ?? data.budget

  return (
    <Page>
      <div className="pm-card px-5 py-4">
        <button
          onClick={() => navigate('/apply')}
          className="mb-2 flex items-center gap-0.5 text-xs text-ink-3 hover:text-brand-500"
        >
          <ChevronLeft size={13} /> 申报记录
        </button>

        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-[20px] font-semibold tracking-[-0.01em] text-ink-1">{displayTitle}</h1>
              {data.typeName && <Tag tone="primary">{data.typeName}</Tag>}
              <ApprovalStatus statusName={data.statusName} />
            </div>
            <p className="mt-1 font-mono text-xs text-ink-4">
              {data.applyNo} · 申请人 {data.applicantName || '—'} · 创建于 {fmtDateTime(data.createdAt)}
            </p>
          </div>
          <div className="flex shrink-0 gap-2">
            {canEdit && (
              <>
                <Button variant="default" icon={Pencil} onClick={() => navigate(`/apply?edit=${id}`)}>
                  编辑
                </Button>
                <Button variant="default" icon={Trash2} onClick={() => setConfirmDelete(true)}>
                  删除
                </Button>
              </>
            )}
            {isApplicant && (isDraft || isRejected) && (
              <Button
                variant="primary"
                icon={Send}
                onClick={async () => {
                  try {
                    await applySubmitApi(id, {})
                    await loadAll()
                    toast.success(isRejected ? '已重新提交审批' : '已提交审批')
                  } catch {
                    /* 请求层已提示 */
                  }
                }}
              >
                {isRejected ? '重新提交' : '提交审批'}
              </Button>
            )}
            {canApprove && (
              <>
                <Button variant="danger" icon={XCircle} onClick={() => { setComment(''); setModal('reject') }}>
                  驳回
                </Button>
                <Button variant="primary" icon={CheckCircle2} onClick={() => { setComment(''); setModal('approve') }}>
                  通过
                </Button>
              </>
            )}
            {data.status === 'pending' && isApplicant && !canApprove && (
              <Button variant="default" icon={Undo2} onClick={() => setModal('withdraw')}>撤回</Button>
            )}
          </div>
        </div>
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1.6fr)_340px]">
        <div className="space-y-4">
          {data.rejectReason && isRejected && (
            <div className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-[13px] leading-5 text-danger-fg">
              驳回原因：{data.rejectReason}
            </div>
          )}

          <Section title="申报信息">
            {(data.typeCode === 'PROJECT_APPLY' || data.postAction === 'CREATE_PROJECT') && (
              <div className="mb-4 grid gap-x-6 gap-y-4 border-b border-line-1 pb-4 sm:grid-cols-2">
                <div>
                  <p className="mb-1 text-xs text-ink-4">项目负责人</p>
                  <p className="text-[13px] leading-6 text-ink-1">{data.leaderName || '—'}</p>
                </div>
              </div>
            )}
            {schema.length ? (
              <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
                {schema
                  .filter((f) => f.type !== 'upload')
                  .map((field) => {
                    const wide = field.type === 'textarea' || field.type === 'dateRange' || field.type === 'multiSelect'
                    return (
                      <div key={field.key} className={wide ? 'sm:col-span-2' : ''}>
                        <p className="mb-1 text-xs text-ink-4">{field.label || field.key}</p>
                        <p className={cn('whitespace-pre-wrap text-[13px] leading-6 text-ink-1', isEmpty(formData[field.key]) && 'text-ink-4')}>
                          {formatValue(field, formData[field.key])}
                        </p>
                      </div>
                    )
                  })}
                {schema.filter((f) => f.type !== 'upload').length === 0 && (
                  <div className="text-xs text-ink-3 sm:col-span-2">该类型暂无展示字段</div>
                )}
              </div>
            ) : (
              // 兜底：极端历史数据没有表单快照时至少展示核心信息
              <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
                <InfoItem label="项目名称" value={data.projectName} />
                <InfoItem label="承担部门" value={data.collegeName} />
                <InfoItem label="申请经费" value={data.budget ? `￥${Number(data.budget).toLocaleString()}` : '—'} />
              </div>
            )}
          </Section>

          {isBudget && (
            <Section
              title="预算落地"
              extra={
                adjust ? (
                  <Tag tone="success" dot>已落地</Tag>
                ) : data.status === 'approved' ? (
                  <Tag tone="warning" dot>落地处理中</Tag>
                ) : null
              }
            >
              {data.status === 'approved' && !adjust && (
                <div className="mb-4 rounded-md border border-line-1 bg-surface-subtle px-3 py-2 text-[13px] leading-5 text-ink-3">
                  审批已通过，预算正在累加到关联项目；若长时间未完成，请到「落地任务」页面查看处理进度。
                </div>
              )}
              {adjust ? (
                <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
                  <InfoItem label="关联项目" value={relatedProjectName} />
                  <InfoItem label="本次追加金额" value={money(adjust.amount ?? budgetAmount)} />
                  <InfoItem label="调整前预算" value={money(adjust.beforeBudget)} />
                  <InfoItem label="调整后预算" value={money(adjust.afterBudget)} />
                  <InfoItem label="落地时间" value={fmtDateTime(adjust.createdTime)} />
                  <InfoItem label="操作人" value={adjust.createdBy} />
                </div>
              ) : (
                <>
                  {data.status !== 'approved' && (
                    <p className="mb-4 text-xs leading-5 text-ink-3">
                      审批通过后，本次预算金额将自动累加到关联项目的预算中。
                    </p>
                  )}
                  <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
                    <InfoItem label="关联项目" value={relatedProjectName} />
                    <InfoItem label="本次金额" value={money(budgetAmount)} />
                  </div>
                </>
              )}
            </Section>
          )}

          {attachmentGroups.map(({ field, files }) => (
            <Section
              key={field.key}
              title={field.label || '申报材料'}
              extra={<span className="text-xs text-ink-4">{files.length} 个文件</span>}
            >
              <div className="space-y-2">
                {files.map((f) => (
                  <div key={f.fileId} className="flex items-center gap-3 rounded-md bg-surface-subtle px-3 py-2.5">
                    <span className="flex h-8 w-8 items-center justify-center rounded-md bg-surface-hover text-ink-3">
                      <FileText size={15} />
                    </span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm text-ink-1">{f.fileName}</p>
                      <p className="text-2xs text-ink-4">
                        {f.bizType} · {fileSize(f.size)}{f.uploaderName ? ` · ${f.uploaderName}` : ''}
                      </p>
                      {Number(f.registerStatus) === 2 && (
                        <p className="mt-0.5 flex items-center gap-1 text-2xs text-warning-fg" title={f.registerError || ''}>
                          未同步到文件中心
                          <button
                            type="button"
                            className="font-medium text-brand-600 hover:underline"
                            onClick={async () => {
                              try {
                                const status = await retryApplyFileRegisterApi(f.fileId)
                                if (Number(status) === 1) toast.success('已同步到文件中心')
                                else toast.warning('同步仍未成功，稍后会自动重试或可再次手动重试')
                                await refreshFiles()
                              } catch {
                                /* 请求层已提示 */
                              }
                            }}
                          >
                            重试
                          </button>
                        </p>
                      )}
                    </div>
                    <Button
                      variant="text"
                      icon={Download}
                      disabled={!f.fileId}
                      title={f.fileId ? '下载附件' : '附件不存在'}
                      onClick={() => downloadFromApi(() => applyFileDownloadApi(f.fileId), f.fileName)}
                    >
                      下载
                    </Button>
                  </div>
                ))}
                {files.length === 0 && <Empty text="没有附件" compact />}
              </div>
            </Section>
          ))}

          {otherFiles.length > 0 && attachmentGroups.length > 0 && (
            <Section title="其他附件" extra={<span className="text-xs text-ink-4">{otherFiles.length} 个文件</span>}>
              <div className="space-y-2">
                {otherFiles.map((f) => (
                  <div key={f.fileId} className="flex items-center gap-3 rounded-md bg-surface-subtle px-3 py-2.5">
                    <FileText size={15} className="text-ink-3" />
                    <span className="min-w-0 flex-1 truncate text-sm text-ink-1">{f.fileName}</span>
                    <Button
                      variant="text"
                      icon={Download}
                      disabled={!f.fileId}
                      onClick={() => downloadFromApi(() => applyFileDownloadApi(f.fileId), f.fileName)}
                    >
                      下载
                    </Button>
                  </div>
                ))}
              </div>
            </Section>
          )}
        </div>

        <div>
          <Section title="审批流程" bodyClassName="px-5 py-4">
            <ApprovalTimeline timeline={data.timeline || []} />
          </Section>
        </div>
      </div>

      <ConfirmModal
        open={confirmDelete}
        onClose={() => !deleting && setConfirmDelete(false)}
        onConfirm={doDelete}
        title="删除申报记录"
        content={`确定删除申报记录「${displayTitle}」吗？删除后不可恢复。`}
        confirmText="确认删除"
        danger
      />

      <Modal
        open={!!modal}
        onClose={() => setModal(null)}
        title={modal === 'reject' ? '驳回申报' : modal === 'withdraw' ? '撤回申报' : '通过当前节点'}
        width={460}
        footer={
          <>
            <Button onClick={() => setModal(null)}>取消</Button>
            <Button
              variant={modal === 'reject' ? 'danger' : 'primary'}
              loading={submitting}
              disabled={modal === 'reject' && !comment.trim()}
              onClick={doAction}
            >
              确认{modal === 'reject' ? '驳回' : modal === 'withdraw' ? '撤回' : '通过'}
            </Button>
          </>
        }
      >
        {modal === 'withdraw' ? (
          <p className="py-2 text-sm leading-6 text-ink-3">撤回后单据回到草稿状态，可修改后重新提交。</p>
        ) : (
          <Field
            label={modal === 'reject' ? '驳回意见' : '审批意见'}
            vertical
            required={modal === 'reject'}
            hint={modal === 'reject' ? '驳回时必须说明原因，申请人会收到通知' : '通过时可留空'}
          >
            <Textarea
              rows={4}
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              placeholder={modal === 'reject' ? '例如：预算科目中设备费占比过高，请调整后重新提交' : '写下你的意见…'}
            />
          </Field>
        )}
      </Modal>
    </Page>
  )
}

function InfoItem({ label, value }) {
  return (
    <div>
      <p className="mb-1 text-xs text-ink-4">{label}</p>
      <p className="text-[13px] leading-6 text-ink-1">{value || '—'}</p>
    </div>
  )
}