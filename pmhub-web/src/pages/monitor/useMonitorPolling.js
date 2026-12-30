import { useEffect, useRef } from 'react'

/**
 * 监控页轮询：按固定间隔触发刷新；浏览器页签隐藏时暂停，
 * 回到前台立即刷新一次，避免后台累积假数据点。
 */
export function useMonitorPolling({ load, intervalMs = 15000, enabled = true }) {
  const loadRef = useRef(load)
  loadRef.current = load
  const wasHiddenRef = useRef(
    typeof document !== 'undefined' && document.visibilityState === 'hidden',
  )

  useEffect(() => {
    const onVisibilityChange = () => {
      const hiddenNow = document.visibilityState === 'hidden'
      if (wasHiddenRef.current && !hiddenNow && enabled) {
        loadRef.current?.()
      }
      wasHiddenRef.current = hiddenNow
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => document.removeEventListener('visibilitychange', onVisibilityChange)
  }, [enabled])

  useEffect(() => {
    if (!enabled) return undefined
    const timer = setInterval(() => {
      if (document.visibilityState === 'hidden') return
      loadRef.current?.()
    }, intervalMs)
    return () => clearInterval(timer)
  }, [enabled, intervalMs])
}