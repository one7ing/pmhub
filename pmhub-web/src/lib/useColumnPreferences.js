import { useCallback, useMemo } from 'react'
import { useSessionState } from './useSessionState'

/**
 * 表格列显隐偏好。
 * 操作列（key=op、无标题列）与显式 hideable:false 的列固定展示，避免把行操作藏没。
 *
 * @param {string} storageKey 表格唯一标识，例如 'apply-list'
 * @param {Array} columns DataTable 列定义
 */
export function useColumnPreferences(storageKey, columns = []) {
  const [hiddenKeys, setHiddenKeys] = useSessionState(`pmhub:columns:${storageKey}`, [])

  const isHideable = useCallback((col) => {
    if (col.hideable === false) return false
    if (col.key === 'op' || col.key === 'actions') return false
    if (!col.title) return false
    return true
  }, [])

  const toggleColumn = useCallback(
    (key) => {
      setHiddenKeys((prev) => {
        const current = Array.isArray(prev) ? prev : []
        const target = columns.find((c) => c.key === key)
        const visibleHideableCount = columns.filter(
          (c) => isHideable(c) && !current.includes(c.key)
        ).length

        // 至少保留一个可隐藏的数据列，避免用户把表格切到几乎空白。
        if (target && !current.includes(key) && visibleHideableCount <= 1) return current
        return current.includes(key) ? current.filter((k) => k !== key) : [...current, key]
      })
    },
    [columns, isHideable, setHiddenKeys]
  )

  const resetColumns = useCallback(() => setHiddenKeys([]), [setHiddenKeys])

  const visibleColumns = useMemo(
    () => columns.filter((col) => !hiddenKeys.includes(col.key)),
    [columns, hiddenKeys]
  )

  return {
    hiddenKeys: Array.isArray(hiddenKeys) ? hiddenKeys : [],
    visibleColumns,
    toggleColumn,
    resetColumns,
    isHideable,
  }
}
