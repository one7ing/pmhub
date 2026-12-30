import { useEffect, useState } from 'react'

/**
 * 会话级状态持久化：列表筛选、分页等在路由切走再返回时保留。
 * 仅存 sessionStorage，关闭标签页后自动清空；读取失败时回退默认值。
 */
export function useSessionState(key, initialValue) {
  const [value, setValue] = useState(() => {
    try {
      const raw = window.sessionStorage.getItem(key)
      return raw === null || raw === undefined ? initialValue : JSON.parse(raw)
    } catch {
      return initialValue
    }
  })

  useEffect(() => {
    try {
      window.sessionStorage.setItem(key, JSON.stringify(value))
    } catch {
      // 隐私模式或存储已满时不影响页面状态
    }
  }, [key, value])

  return [value, setValue]
}
