/** 轻量 className 合并，避免为此引入 clsx 依赖 */
export function cn(...args) {
  const out = []
  const walk = (v) => {
    if (!v) return
    if (typeof v === 'string' || typeof v === 'number') out.push(String(v))
    else if (Array.isArray(v)) v.forEach(walk)
    else if (typeof v === 'object') {
      Object.keys(v).forEach((k) => v[k] && out.push(k))
    }
  }
  args.forEach(walk)
  return out.join(' ')
}
