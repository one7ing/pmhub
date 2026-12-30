import { useEffect, useMemo, useState } from 'react'
import { deptListApi } from '@/api/system'

/**
 * 部门下拉选项：项目列表 / 台账 / 预算共用。
 * 后端 /system/dept/list 对部分角色无权限时静默回落为空，调用方再传已有项目里出现过的部门兜底合并。
 */
export function useDeptOptions(extra = []) {
  const [list, setList] = useState([])

  useEffect(() => {
    let alive = true
    // 部门字典仅管理员 / 部门负责人有权限，普通成员 403 时静默回落，由调用方用已有项目中的部门兜底
    deptListApi({}, { silent: true })
      .then((r) => {
        if (!alive) return
        const arr = Array.isArray(r) ? r : r?.data || r?.list || r?.rows || []
        setList(
          (Array.isArray(arr) ? arr : [])
            .filter((d) => d && (d.deptId || d.id) && !(d.children && d.children.length && !d.deptName))
            .map((d) => ({ label: d.deptName || d.name || String(d.deptId || d.id), value: Number(d.deptId || d.id) }))
        )
      })
      .catch(() => {
        if (alive) setList([])
      })
    return () => {
      alive = false
    }
  }, [])

  return useMemo(() => {
    const merged = [...list]
    ;(extra || []).forEach((e) => {
      if (!e?.collegeId) return
      if (!merged.some((m) => String(m.value) === String(e.collegeId))) {
        merged.push({ label: e.collegeName || String(e.collegeId), value: Number(e.collegeId) })
      }
    })
    return merged
  }, [list, extra])
}