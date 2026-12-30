import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowLeft, Copy, Plus, Trash2 } from 'lucide-react'
import { Button, ConfirmModal, DataTable, Page, Tag, toast } from '@/ui'
import { testTemplateCopyApi, testTemplateDeleteApi, testTemplateListApi } from '@/api/test'
import { fmtTime } from './shared.jsx'

/** 测试报告模板列表（仅管理员可新建/编辑/复制/删除） */
export default function ReportTemplates() {
  const navigate = useNavigate()
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [deleting, setDeleting] = useState(null)

  const load = useCallback(() => {
    setLoading(true)
    testTemplateListApi()
      .then((r) => setRows(Array.isArray(r) ? r : []))
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const copyTemplate = async (row) => {
    try {
      await testTemplateCopyApi(row.id)
      toast.success(`已复制模板「${row.name}」`)
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  const removeTemplate = async () => {
    if (!deleting) return
    try {
      await testTemplateDeleteApi(deleting.id)
      toast.success('模板已删除')
      setDeleting(null)
      load()
    } catch {
      /* 请求层已提示 */
    }
  }

  return (
    <Page>
      <div className="flex items-center gap-2">
        <button
          type="button"
          className="flex h-8 w-8 items-center justify-center rounded-[8px] text-ink-3 hover:bg-surface-hover hover:text-ink-1"
          title="返回报告列表"
          onClick={() => navigate('/test/reports')}
        >
          <ArrowLeft size={17} />
        </button>
        <h1 className="text-[20px] font-semibold text-ink-0">测试报告模板</h1>
        <span className="text-[13px] text-ink-4">模板决定测试报告的组件构成与展示顺序，默认模板用于未指定模板的场景</span>
        <div className="ml-auto">
          <Button icon={Plus} onClick={() => navigate('/test/reports/templates/new/edit')}>
            新建模板
          </Button>
        </div>
      </div>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey="id"
          columns={[
            {
              key: 'name',
              title: '模板名称',
              ellipsis: true,
              render: (r) => (
                <button
                  type="button"
                  className="flex items-center gap-2 text-left font-medium text-ink-1 hover:text-brand-500"
                  onClick={() => navigate(`/test/reports/templates/${r.id}/edit`)}
                >
                  <span className="truncate">{r.name}</span>
                  {r.isDefault === 1 && <Tag tone="primary">默认</Tag>}
                </button>
              ),
            },
            { key: 'componentCount', title: '组件数', width: 90, render: (r) => <span className="tabular-nums text-ink-3">{Number(r.componentCount || 0)}</span> },
            { key: 'updatedTime', title: '更新时间', width: 160, render: (r) => <span className="tabular-nums text-ink-3">{fmtTime(r.updatedTime)}</span> },
            {
              key: 'op',
              title: '操作',
              width: 190,
              render: (r) => (
                <div className="flex items-center gap-1">
                  <Button size="xs" variant="text" onClick={() => navigate(`/test/reports/templates/${r.id}/edit`)}>
                    编辑
                  </Button>
                  <Button size="xs" variant="text" icon={Copy} onClick={() => copyTemplate(r)}>
                    复制
                  </Button>
                  <Button
                    size="xs"
                    variant="text"
                    icon={Trash2}
                    disabled={r.isDefault === 1}
                    title={r.isDefault === 1 ? '默认模板不可删除' : '删除模板'}
                    onClick={() => setDeleting(r)}
                  >
                    删除
                  </Button>
                </div>
              ),
            },
          ]}
          emptyText="暂无报告模板"
        />
      </div>

      <ConfirmModal
        open={!!deleting}
        onClose={() => setDeleting(null)}
        onConfirm={removeTemplate}
        title="删除报告模板"
        content={`确定删除模板「${deleting?.name || ''}」吗？使用该模板的测试报告将回退为默认模板展示。`}
        danger
        confirmText="删除"
      />
    </Page>
  )
}