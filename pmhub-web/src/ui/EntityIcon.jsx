import { cn } from '@/lib/cn'

/**
 * 实体图标：圆角方块色底 + 白色实心图形，资源来自开源实心图标库 Solar Bold，
 * 存放于 public/icons/solid，避免手绘 SVG 与单色描边风格。
 */
export default function EntityIcon({ icon, tone = 'blue', size = 32, radius, glyphScale = 0.56, className, title }) {
  const corner = radius ?? Math.round(size * 0.24)
  const glyph = Math.max(12, Math.round(size * glyphScale))

  return (
    <span
      className={cn('entity-icon', `entity-tone-${tone}`, className)}
      style={{ width: size, height: size, borderRadius: corner }}
      title={title}
      aria-hidden={title ? undefined : true}
    >
      <span
        className="entity-icon-glyph"
        style={{
          width: glyph,
          height: glyph,
          WebkitMaskImage: `url(/icons/solid/${icon}.svg)`,
          maskImage: `url(/icons/solid/${icon}.svg)`,
        }}
      />
    </span>
  )
}