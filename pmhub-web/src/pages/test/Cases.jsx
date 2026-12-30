import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Plus, Star } from 'lucide-react'
import { Button, DataTable, Page, PageHeader, SearchInput, Toolbar } from '@/ui'
import { testLibraryFavoriteApi, testLibraryListApi, testPropertyConfigListApi } from '@/api/test'
import { LibraryFormModal } from './components'
import { fmtTime } from './shared.jsx'

/** 用例：团队共享用例库列表 */
export default function Cases() {
  const navigate = useNavigate()
  const [keyword, setKeyword] = useState('')
  const [applied, setApplied] = useState('')
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [libOpen, setLibOpen] = useState(false)
  const [configs, setConfigs] = useState([])

  const load = useCallback(() => {
    setLoading(true)
    testLibraryListApi(applied || undefined)
      .then((r) => setRows(Array.isArray(r) ? r : r?.list || []))
      .catch(() => setRows([]))
      .finally(() => setLoading(false))
  }, [applied])

  useEffect(() => {
    load()
  }, [load])

  const toggleFavorite = async (row) => {
    try {
      await testLibraryFavoriteApi(row.id, !row.favorite)
      setRows((list) => list.map((l) => (l.id === row.id ? { ...l, favorite: !row.favorite } : l)))
    } catch {
      /* 请求层已提示 */
    }
  }

  const openCreate = () => {
    testPropertyConfigListApi()
      .then((r) => setConfigs(Array.isArray(r) ? r : []))
      .catch(() => setConfigs([]))
    setLibOpen(true)
  }

  return (
    <Page>
      <PageHeader
        title="测试管理 / 用例"
        description="团队共享用例库：所有成员默认可以查看用例库与用例，写操作按各用例库的权限配置控制。"
        extra={
          <Button icon={Plus} onClick={openCreate}>
            新建用例库
          </Button>
        }
      />

      <Toolbar>
        <SearchInput
          value={keyword}
          onChange={setKeyword}
          placeholder="搜索用例库名称"
          className="w-[260px]"
          onClear={() => setApplied('')}
          onKeyDown={(e) => {
            if (e.key === 'Enter') setApplied(keyword.trim())
          }}
        />
        <Button size="sm" variant="default" onClick={() => setApplied(keyword.trim())}>
          搜索
        </Button>
        <span className="ml-auto text-xs text-ink-4">
          共 <span className="tabular-nums text-ink-2">{rows.length}</span> 个用例库
        </span>
      </Toolbar>

      <div className="pm-card overflow-hidden">
        <DataTable
          data={rows}
          loading={loading}
          rowKey="id"
          onRowClick={(r) => navigate(`/test/cases/${r.id}`)}
          columns={[
            {
              key: 'name',
              title: '用例库名称',
              ellipsis: true,
              render: (r) => (
                <span className="flex min-w-0 items-center gap-2">
                  <button
                    type="button"
                    title={r.favorite ? '取消收藏' : '收藏'}
                    onClick={(e) => {
                      e.stopPropagation()
                      toggleFavorite(r)
                    }}
                    className={`shrink-0 ${r.favorite ? 'text-warning' : 'text-ink-4 hover:text-warning'}`}
                  >
                    <Star size={15} strokeWidth={1.9} fill={r.favorite ? 'currentColor' : 'none'} />
                  </button>
                  <span className="truncate font-medium text-ink-1">{r.name}</span>
                </span>
              ),
            },
            {
              key: 'caseCount',
              title: '用例数量',
              width: 110,
              align: 'right',
              render: (r) => <span className="tabular-nums text-ink-2">{Number(r.caseCount || 0)}</span>,
            },
            {
              key: 'updatedTime',
              title: '更新时间',
              width: 170,
              render: (r) => <span className="tabular-nums text-ink-3">{fmtTime(r.updatedTime || r.createdTime)}</span>,
            },
            {
              key: 'op',
              title: '操作',
              width: 100,
              align: 'center',
              render: (r) => (
                <button
                  type="button"
                  className="text-[13px] text-brand-500 hover:text-brand-600"
                  onClick={(e) => {
                    e.stopPropagation()
                    navigate(`/test/cases/${r.id}/settings/info`)
                  }}
                >
                  设置
                </button>
              ),
            },
          ]}
          emptyText="暂无用例库，点右上角「新建用例库」开始"
        />
      </div>

      <LibraryFormModal
        open={libOpen}
        onClose={() => setLibOpen(false)}
        configs={configs}
        onSaved={(id) => {
          if (id) navigate(`/test/cases/${id}`)
        }}
      />
    </Page>
  )
}