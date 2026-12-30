import { useEffect, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuthStore } from '@/store/auth'
import { setUnauthorizedHandler } from '@/lib/http'
import { Loading } from '@/ui'

/** 登录态守卫：无 token 回登录页，有 token 未取用户信息则补一次 */
export default function AuthGuard({ children }) {
  const location = useLocation()
  const token = useAuthStore((s) => s.token)
  const user = useAuthStore((s) => s.user)
  const fetchInfo = useAuthStore((s) => s.fetchInfo)
  const [ready, setReady] = useState(() => !!user)

  useEffect(() => {
    setUnauthorizedHandler(() => {
      useAuthStore.setState({ token: '', user: null })
      window.location.href = '/login'
    })
  }, [])

  useEffect(() => {
    if (!token) return
    if (user) {
      setReady(true)
      return
    }
    let dead = false
    fetchInfo()
      .catch(() => {})
      .finally(() => !dead && setReady(true))
    return () => {
      dead = true
    }
  }, [token, user, fetchInfo])

  if (!token) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }

  if (!ready) {
    return (
      <div className="flex h-full items-center justify-center">
        <Loading text="正在加载工作空间…" />
      </div>
    )
  }

  return children
}
