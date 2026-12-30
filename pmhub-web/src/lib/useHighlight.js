import { useEffect } from 'react'
import { useSearchParams } from 'react-router-dom'

/**
 * 从 URL 读取 highlight 参数，定位表格中对应行并闪烁提示。
 * 用于提醒中心「去处理 / 查看」跳转后让用户一眼看到目标数据。
 * @param {boolean} ready 列表数据是否已加载完成
 */
export function useHighlightRow(ready) {
  const [params, setParams] = useSearchParams()
  const highlight = params.get('highlight')

  useEffect(() => {
    if (!highlight || !ready) return undefined
    let tries = 0
    let timer
    const attempt = () => {
      const el = document.querySelector(`[data-row-key="${CSS.escape(highlight)}"]`)
      if (el) {
        el.scrollIntoView({ block: 'center', behavior: 'smooth' })
        el.classList.add('pm-row-flash')
        setTimeout(() => el.classList.remove('pm-row-flash'), 2600)
        const next = new URLSearchParams(params)
        next.delete('highlight')
        setParams(next, { replace: true })
        return
      }
      if (++tries < 40) timer = setTimeout(attempt, 80)
    }
    attempt()
    return () => clearTimeout(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [highlight, ready])
}