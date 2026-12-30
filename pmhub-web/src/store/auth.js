import { create } from 'zustand'
import { getToken, setToken } from '@/lib/http'
import { loginApi, logoutApi, getInfoApi } from '@/api/auth'

export const useAuthStore = create((set, get) => ({
  token: getToken(),
  user: null,
  roles: [],
  permissions: [],
  loadingInfo: false,

  isLoggedIn: () => !!get().token,

  setToken: (t) => {
    setToken(t)
    set({ token: t })
  },

  login: async ({ username, password }) => {
    const res = await loginApi({ username, password })
    const token = res?.access_token || res?.token
    if (!token) throw new Error('登录接口没有返回 token')
    setToken(token)
    set({ token })
    await get().fetchInfo()
    return res
  },

  fetchInfo: async () => {
    set({ loadingInfo: true })
    try {
      const res = await getInfoApi()
      set({
        user: res?.user || null,
        roles: res?.roles || [],
        permissions: res?.permissions || [],
      })
      return res
    } finally {
      set({ loadingInfo: false })
    }
  },

  logout: async () => {
    try {
      await logoutApi()
    } catch {
      /* 忽略：本地清理优先 */
    }
    setToken('')
    set({ token: '', user: null, roles: [], permissions: [] })
  },

  hasPerm: (perm) => {
    const { permissions = [], roles = [] } = get()
    if (roles.includes('admin') || permissions.includes('*:*:*')) return true
    return permissions.includes(perm)
  },
}))
