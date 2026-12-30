import { useState } from 'react'
import { cn } from '@/lib/cn'

/** 轻量 tooltip：hover 150ms 后出现，避免为此引入额外依赖 */
export default function Tooltip({ content, children, side = 'top', className }) {
  const [show, setShow] = useState(false)
  if (!content) return children

  const pos =
    side === 'top'
      ? 'bottom-full left-1/2 -translate-x-1/2 mb-1.5'
      : side === 'bottom'
        ? 'top-full left-1/2 -translate-x-1/2 mt-1.5'
        : side === 'bottom-start'
          ? 'top-full left-0 mt-1.5'
          : side === 'right'
          ? 'left-full top-1/2 -translate-y-1/2 ml-2'
          : 'right-full top-1/2 -translate-y-1/2 mr-2'

  return (
    <span
      className={cn('relative inline-flex', className)}
      onMouseEnter={() => setShow(true)}
      onMouseLeave={() => setShow(false)}
    >
      {children}
      {show && (
        <span
          className={cn(
            'pointer-events-none absolute z-[400] w-max max-w-[260px] whitespace-normal rounded-[6px] bg-[#2d2d2e] px-2 py-1 text-xs leading-5 text-white shadow-pop',
            pos
          )}
        >
          {content}
        </span>
      )}
    </span>
  )
}

/** 说明小图标 + tooltip：固定在标题下方左对齐，避免被顶栏或面板裁切 */
export function HelpHint({ content }) {
  return (
    <Tooltip content={content} side="bottom-start">
      <span className="ml-1 inline-flex h-3.5 w-3.5 cursor-help items-center justify-center rounded-full border border-line-2 text-[10px] text-ink-4">
        ?
      </span>
    </Tooltip>
  )
}
