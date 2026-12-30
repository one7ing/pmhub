import { create } from 'zustand'
import { persist } from 'zustand/middleware'

/**
 * 全局「当前项目」上下文。
 * 对齐 ONES：顶部「项目：xxx ▾」选定一次，排期 / 预算 / 统计等子页面都跟随这个项目切换，
 * 页面内不再各自维护一份 projectId。
 */
export const useProjectStore = create(
  persist(
    (set, get) => ({
      projectId: '',
      projectName: '',
      setProject: (projectId, projectName = '') => set({ projectId, projectName }),
      /** 项目列表加载完以后兜底：没选过就取第一个，选过的被删了就回落到第一个 */
      ensureProject: (list = []) => {
        if (!list.length) return set({ projectId: '', projectName: '' })
        const cur = get().projectId
        if (cur && list.some((p) => p.projectId === cur)) return
        set({ projectId: list[0].projectId, projectName: list[0].projectName || '' })
      },
    }),
    { name: 'pmhub_project_ctx' }
  )
)