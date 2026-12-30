import EntityIcon from './EntityIcon'

/**
 * 项目统一图标：蓝底白色实心项目图形（ONES Project 风格），所有项目一致。
 */
export default function ProjectIcon({ name = '', size = 30, className }) {
  return (
    <EntityIcon
      icon="project"
      tone="blue"
      size={size}
      radius={Math.max(2, Math.round(size * 0.12))}
      glyphScale={0.62}
      className={className}
      title={name || undefined}
    />
  )
}