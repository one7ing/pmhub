import { forwardRef } from 'react'
import { Loader2 } from 'lucide-react'
import { cn } from '@/lib/cn'
import ElIcon from './ElIcon'

const VARIANTS = {
  primary: 'bg-brand-500 text-white hover:bg-brand-600 active:bg-brand-700 border-transparent',
  success: 'bg-success text-white hover:brightness-95 active:brightness-90 border-transparent',
  default: 'bg-surface-card text-ink-2 border-line-1 hover:border-brand-300 hover:bg-brand-50 hover:text-brand-500',
  ghost: 'text-ink-2 border-transparent hover:bg-surface-hover hover:text-ink-1',
  text: 'h-6 px-1.5 rounded-[4px] text-brand-500 border-transparent hover:bg-brand-50',
  danger: 'bg-danger text-white hover:bg-[#dd3a2f] active:bg-[#c93228] border-transparent',
  dark: 'bg-ink-1 text-white border-transparent hover:bg-black',
}

const SIZES = {
  xs: 'h-6 px-2 text-xs rounded-[4px]',
  sm: 'h-7 px-2.5 text-xs rounded-[4px]',
  md: 'h-8 px-3 text-[13px] rounded-[5px]',
  lg: 'h-9 px-3.5 text-sm rounded-[5px]',
}

const Button = forwardRef(function Button(
  { variant = 'default', size = 'md', icon: Icon, iconName, iconRight: IconRight, loading, className, children, ...rest },
  ref
) {
  return (
    <button
      ref={ref}
      className={cn(
        'pm-btn focus-ring',
        VARIANTS[variant] || VARIANTS.default,
        variant !== 'text' && (SIZES[size] || SIZES.md),
        className
      )}
      disabled={loading || rest.disabled}
      {...rest}
    >
      {loading ? (
        <Loader2 size={14} className="animate-spin" />
      ) : iconName ? (
        <ElIcon name={iconName} size={size === 'xs' ? 13 : 15} />
      ) : (
        Icon && <Icon size={size === 'xs' ? 13 : 15} strokeWidth={1.9} />
      )}
      {children}
      {IconRight && <IconRight size={14} strokeWidth={1.9} />}
    </button>
  )
})

export default Button

/** 只放图标的方形按钮，工具栏里大量使用 */
export const IconButton = forwardRef(function IconButton(
  { icon: Icon, size = 28, className, tip, active, ...rest },
  ref
) {
  return (
    <button
      ref={ref}
      title={tip}
      className={cn(
        'inline-flex items-center justify-center rounded-[8px] text-ink-3 transition-[background-color,color] duration-200 hover:bg-surface-hover hover:text-ink-1 focus-ring',
        active && 'bg-brand-50 text-brand-500',
        className
      )}
      style={{ width: size, height: size }}
      {...rest}
    >
      <Icon size={16} strokeWidth={1.9} />
    </button>
  )
})
