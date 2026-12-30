import { useNavigate } from 'react-router-dom'
import { Compass, Home, Search } from 'lucide-react'
import { Page, Button } from '@/ui'

export default function NotFound() {
  const navigate = useNavigate()
  return (
    <Page className="flex min-h-[70vh] flex-col items-center justify-center text-center">
      <div className="relative mb-6 flex h-24 w-24 items-center justify-center rounded-full bg-brand-50 text-brand-500">
        <Compass size={40} strokeWidth={1.6} />
        <span className="absolute -right-2 -top-2 rounded-full border border-brand-100 bg-white px-2 py-0.5 text-2xs text-brand-500">
          404
        </span>
      </div>
      <h1 className="text-2xl font-medium tracking-tight text-ink-1">页面走丢了</h1>
      <p className="mt-2 max-w-[420px] text-sm leading-6 text-ink-3">
        地址可能已经变更，或者你没有访问这个页面的权限。可以回到工作台，或用 Ctrl K 搜索项目与任务。
      </p>
      <div className="mt-6 flex items-center gap-2">
        <Button variant="primary" icon={Home} onClick={() => navigate('/')}>回到工作台</Button>
        <Button variant="default" icon={Search} onClick={() => navigate('/projects')}>浏览项目</Button>
      </div>
    </Page>
  )
}
