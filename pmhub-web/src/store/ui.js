import { create } from 'zustand'
import { persist } from 'zustand/middleware'

/** 读取本地持久化的主题，默认浅色 */
const initialTheme = (() => {
  try {
    const saved = JSON.parse(localStorage.getItem('pmhub_ui') || '{}')?.state?.theme
    return saved === 'dark' ? 'dark' : 'light'
  } catch {
    return 'light'
  }
})()

export const useUiStore = create(
  persist(
    (set) => ({
      sidebarCollapsed: false,
      toggleSidebar: () => set((s) => ({ sidebarCollapsed: !s.sidebarCollapsed })),
      setSidebar: (v) => set({ sidebarCollapsed: v }),
      tableDensity: 'comfortable',
      toggleTableDensity: () =>
        set((s) => ({ tableDensity: s.tableDensity === 'compact' ? 'comfortable' : 'compact' })),
      setTableDensity: (tableDensity) =>
        set({ tableDensity: tableDensity === 'compact' ? 'compact' : 'comfortable' }),
      appKey: 'workbench',
      setApp: (appKey) => set({ appKey }),
      theme: initialTheme,
      setTheme: (theme) => set({ theme: theme === 'dark' ? 'dark' : 'light' }),
      toggleTheme: () => set((s) => ({ theme: s.theme === 'dark' ? 'light' : 'dark' })),
    }),
    { name: 'pmhub_ui' }
  )
)

/** 将当前主题同步到 <html> 的 data-theme，供 CSS 变量切换 */
export function applyTheme(theme) {
  document.documentElement.dataset.theme = theme === 'dark' ? 'dark' : 'light'
}
