import { useState } from 'react'
import {
  Page,
  PageHeader,
  Section,
  Button,
  IconButton,
  Tag,
  Avatar,
  Input,
  SearchInput,
  Select,
  Checkbox,
  Switch,
  Tabs,
  Progress,
  DataTable,
  Empty,
} from '@/ui'
import { Plus, Search, Download, Trash2 } from 'lucide-react'

const COLOR_GROUPS = [
  {
    title: '文字',
    tokens: [
      ['--ink-1', '主要标题 / 关键数据'],
      ['--ink-2', '正文 / 表格主字段'],
      ['--ink-3', '次级文字'],
      ['--ink-4', '辅助说明 / 占位'],
      ['--ink-5', '禁用 / 最弱信息'],
    ],
  },
  {
    title: '背景与边框',
    tokens: [
      ['--bg-page', '页面底色'],
      ['--bg-card', '卡片底色'],
      ['--surface-subtle', '表头 / 嵌入块'],
      ['--surface-hover', '行 hover'],
      ['--line-1', '强边框 / 输入框'],
      ['--line-3', '分隔线 / 弱边框'],
    ],
  },
  {
    title: '语义色',
    tokens: [
      ['--brand-500', '主色 / 链接 / 选中'],
      ['--success-fg', '成功文字'],
      ['--warning-fg', '警告文字'],
      ['--danger-fg', '危险文字'],
      ['--info-fg', '中性信息'],
    ],
  },
]

const TYPE_SCALE = [
  ['页面标题', 'text-[22px] font-semibold', '项目申报'],
  ['区块标题', 'text-[15px] font-semibold', '基本信息'],
  ['表格表头', 'text-[13px] font-semibold', '项目名称'],
  ['正文主数据', 'text-sm font-medium', '区域教材数字化共建项目'],
  ['正文', 'text-sm text-ink-2', '项目编号 PRJ-2026-001'],
  ['辅助信息', 'text-xs text-ink-4', '最近更新于 2 小时前'],
  ['数字指标', 'tnum text-[24px] font-semibold', '128'],
]

const TABLE_DATA = [
  { id: 1, name: '区域教材数字化资源共建', owner: '张主管', status: '审批中', progress: 72 },
  { id: 2, name: '跨模态检索评测平台', owner: '王总监', status: '已通过', progress: 100 },
  { id: 3, name: '出版知识库 RAG 问答', owner: '李经理', status: '草稿', progress: 35 },
]

const STATUS_TONE = { 审批中: 'warning', 已通过: 'success', 草稿: 'default' }

export default function Styleguide() {
  const [tab, setTab] = useState('colors')
  const [checked, setChecked] = useState(true)
  const [switched, setSwitched] = useState(true)
  const [select, setSelect] = useState('all')

  return (
    <Page width={1200}>
      <PageHeader
        title="UI 组件规范"
        description="仅开发环境可访问，用于统一 PMHub 的颜色、字体、控件与表格密度。"
        tabs={
          <Tabs
            value={tab}
            onChange={setTab}
            items={[
              { key: 'colors', label: '颜色与字体' },
              { key: 'controls', label: '表单与按钮' },
              { key: 'data', label: '数据展示' },
            ]}
          />
        }
      />

      {tab === 'colors' && (
        <div className="space-y-4">
          {COLOR_GROUPS.map((group) => (
            <Section key={group.title} title={group.title}>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {group.tokens.map(([token, usage]) => (
                  <div key={token} className="flex items-center gap-3 rounded-lg border border-line-3 p-3">
                    <span
                      className="h-10 w-10 shrink-0 rounded-lg border border-line-3"
                      style={{ backgroundColor: `var(${token})` }}
                    />
                    <div className="min-w-0">
                      <p className="truncate font-mono text-xs font-semibold text-ink-1">{token}</p>
                      <p className="mt-0.5 truncate text-xs text-ink-4">{usage}</p>
                    </div>
                  </div>
                ))}
              </div>
            </Section>
          ))}

          <Section title="字体层级">
            <div className="divide-y divide-line-3">
              {TYPE_SCALE.map(([name, className, sample]) => (
                <div key={name} className="flex flex-col gap-1 py-3 sm:flex-row sm:items-center sm:gap-6">
                  <span className="w-24 shrink-0 text-xs text-ink-4">{name}</span>
                  <span className={`${className} text-ink-1`}>{sample}</span>
                  <code className="sm:ml-auto text-[11px] text-ink-5">{className}</code>
                </div>
              ))}
            </div>
          </Section>
        </div>
      )}

      {tab === 'controls' && (
        <div className="space-y-4">
          <Section title="按钮">
            <div className="flex flex-wrap items-center gap-3">
              <Button variant="primary" icon={Plus}>主要操作</Button>
              <Button variant="default" icon={Download}>次要操作</Button>
              <Button variant="danger" icon={Trash2}>危险操作</Button>
              <Button variant="text">文字按钮</Button>
              <IconButton icon={Search} label="搜索" />
              <Button disabled>禁用状态</Button>
            </div>
          </Section>

          <Section title="表单">
            <div className="grid gap-4 md:grid-cols-2">
              <div>
                <label className="mb-1.5 block text-[13px] font-semibold text-ink-1">项目名称</label>
                <Input placeholder="请输入项目名称" />
              </div>
              <div>
                <label className="mb-1.5 block text-[13px] font-semibold text-ink-1">搜索</label>
                <SearchInput placeholder="搜索项目 / 编号" />
              </div>
              <div>
                <label className="mb-1.5 block text-[13px] font-semibold text-ink-1">状态</label>
                <Select
                  value={select}
                  onChange={setSelect}
                  options={[
                    { label: '全部状态', value: 'all' },
                    { label: '审批中', value: 'pending' },
                    { label: '已通过', value: 'approved' },
                  ]}
                />
              </div>
              <div className="flex items-end gap-6 pb-2">
                <Checkbox checked={checked} onChange={setChecked}>复选框</Checkbox>
                <Switch checked={switched} onChange={setSwitched} />
              </div>
            </div>
          </Section>

          <Section title="标签与头像">
            <div className="flex flex-wrap items-center gap-3">
              <Tag tone="primary">主要</Tag>
              <Tag tone="success">已通过</Tag>
              <Tag tone="warning">审批中</Tag>
              <Tag tone="danger">已驳回</Tag>
              <Tag tone="default">草稿</Tag>
              <Avatar name="周滔" size={32} />
              <Avatar name="张主管" size={32} />
            </div>
          </Section>
        </div>
      )}

      {tab === 'data' && (
        <div className="space-y-4">
          <Section
            title="表格"
            extra={<Button variant="primary" size="sm" icon={Plus}>新建</Button>}
            bodyClassName="p-0"
          >
            <DataTable
              data={TABLE_DATA}
              rowKey="id"
              columns={[
                { key: 'name', title: '项目名称', render: (r) => <span className="font-medium text-ink-1">{r.name}</span> },
                { key: 'owner', title: '负责人', width: 120 },
                {
                  key: 'status',
                  title: '状态',
                  width: 110,
                  render: (r) => <Tag tone={STATUS_TONE[r.status]}>{r.status}</Tag>,
                },
                {
                  key: 'progress',
                  title: '进度',
                  width: 180,
                  render: (r) => <Progress value={r.progress} size="sm" />,
                },
              ]}
            />
          </Section>

          <Section title="空状态">
            <Empty text="暂无数据" description="这是空状态说明，只在需要引导时展示。" action={<Button variant="primary">立即新建</Button>} />
          </Section>
        </div>
      )}
    </Page>
  )
}
