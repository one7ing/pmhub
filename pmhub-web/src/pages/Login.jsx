import { useState } from 'react'
import { useLocation, useNavigate, Navigate } from 'react-router-dom'
import { Loader2, User, Lock } from 'lucide-react'
import { useAuthStore } from '@/store/auth'
import { cn } from '@/lib/cn'

const PILLARS = ['任务拆解与排期', '审批流可视化配置', '风险自动预警']

export default function Login() {
  const navigate = useNavigate()
  const location = useLocation()
  const token = useAuthStore((s) => s.token)
  const login = useAuthStore((s) => s.login)
  const [form, setForm] = useState({ username: 'admin', password: '123456' })
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  if (token) return <Navigate to="/" replace />

  const submit = async (e) => {
    e.preventDefault()
    if (!form.username.trim() || !form.password.trim()) {
      setError('请输入账号和密码')
      return
    }
    setError('')
    setLoading(true)
    try {
      await login(form)
      navigate(location.state?.from || '/', { replace: true })
    } catch (err) {
      setError(err?.message || '登录失败，请确认账号密码')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-full flex-col items-center justify-center bg-surface-page px-5 py-12">
      <div className="w-full max-w-[360px]">
        <div className="rounded-[6px] border border-line-2 bg-surface-card px-7 pb-6 pt-7">
          {/* 品牌 */}
          <div className="flex items-center gap-2.5">
            <img src="/logo.png" alt="pmhub" className="h-8 w-8 select-none object-contain" />
            <div className="leading-tight">
              <div className="text-[18px] font-bold text-ink-0">pmhub</div>
              <div className="mt-1 text-2xs text-ink-3">智能项目管理平台</div>
            </div>
          </div>

          <h1 className="mt-6 text-[18px] font-semibold leading-7 text-ink-0">登录</h1>
          <p className="mt-1 text-[13px] leading-5 text-ink-3">
            登录后进入工作台，管理项目、任务、审批与台账。
          </p>

          <form onSubmit={submit} className="mt-5">
            <label className="mb-1.5 block text-[13px] text-ink-2">账号</label>
            <div className="relative">
              <User size={15} strokeWidth={2} className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-4" />
              <input
                value={form.username}
                onChange={(e) => setForm((f) => ({ ...f, username: e.target.value }))}
                placeholder="请输入账号"
                autoComplete="username"
                className="h-[36px] w-full rounded-[5px] border border-line-1 bg-surface-card pl-9 pr-3 text-[13px] text-ink-1 outline-none transition-[border-color,box-shadow] placeholder:text-ink-5 hover:border-[#b5bfce] focus:border-brand-500 focus:shadow-[0_0_0_2px_rgba(31,111,255,0.12)]"
              />
            </div>

            <label className="mb-1.5 mt-4 block text-[13px] text-ink-2">密码</label>
            <div className="relative">
              <Lock size={15} strokeWidth={2} className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-4" />
              <input
                type="password"
                value={form.password}
                onChange={(e) => setForm((f) => ({ ...f, password: e.target.value }))}
                placeholder="请输入密码"
                autoComplete="current-password"
                className="h-[36px] w-full rounded-[5px] border border-line-1 bg-surface-card pl-9 pr-3 text-[13px] text-ink-1 outline-none transition-[border-color,box-shadow] placeholder:text-ink-5 hover:border-[#b5bfce] focus:border-brand-500 focus:shadow-[0_0_0_2px_rgba(31,111,255,0.12)]"
              />
            </div>

            {error && <p className="mt-2 text-xs text-red-500">{error}</p>}

            <div className="mt-4 flex items-center justify-between text-xs text-ink-3">
              <label className="flex cursor-pointer items-center gap-1.5">
                <input type="checkbox" defaultChecked className="accent-brand-500" />
                7 天内免登录
              </label>
              <span className="text-ink-4">忘记密码请联系管理员</span>
            </div>

            <button
              type="submit"
              disabled={loading}
              className={cn(
                'mt-5 flex h-[36px] w-full items-center justify-center gap-2 rounded-[5px] bg-brand-500 text-[13px] font-medium text-white',
                'transition-colors hover:bg-brand-600 active:bg-brand-700 disabled:opacity-60'
              )}
            >
              {loading ? <Loader2 size={15} className="animate-spin" /> : null}
              {loading ? '正在登录…' : '登 录'}
            </button>
          </form>

        </div>

        {/* 平台能力，仅作定位说明，不含任何教育场景文案 */}
        <div className="mt-4 flex flex-wrap items-center justify-center gap-x-2 gap-y-1.5">
          {PILLARS.map((p, i) => (
            <span key={p} className="flex items-center gap-2 text-2xs text-ink-4">
              {i > 0 && <span className="h-2.5 w-px bg-line-1" />}
              {p}
            </span>
          ))}
        </div>

      </div>

      <div className="mt-6 text-2xs text-ink-4">© 2026 PmHub · SpringCloud</div>
    </div>
  )
}
