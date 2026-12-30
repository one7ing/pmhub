const KEY = 'pmhub_recent'

export function pushRecent(item) {
  if (!item?.path || !item?.title) return
  try {
    const list = getRecents().filter((x) => x.path !== item.path)
    list.unshift({ ...item, at: Date.now() })
    localStorage.setItem(KEY, JSON.stringify(list.slice(0, 6)))
  } catch {
    /* localStorage 不可用时忽略 */
  }
}

export function getRecents() {
  try {
    const list = JSON.parse(localStorage.getItem(KEY) || '[]')
    return Array.isArray(list) ? list : []
  } catch {
    return []
  }
}
