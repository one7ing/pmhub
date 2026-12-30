import { forwardRef } from 'react'
import { Search, X } from 'lucide-react'
import { cn } from '@/lib/cn'

const hasCustomWidth = (className) => /(^|\s)w-/.test(className || '')

const FIELD_BOX =
  'flex h-[32px] items-center gap-1.5 rounded-[5px] border border-line-1 bg-surface-card px-2.5 ' +
  'transition-[border-color,box-shadow] duration-150 ' +
  'hover:border-[#b5bfce] focus-within:border-brand-500 focus-within:shadow-[0_0_0_2px_rgba(31,111,255,0.12)]'

const Input = forwardRef(function Input({ className, prefix, suffix, ...rest }, ref) {
  const widthClass = hasCustomWidth(className) ? '' : 'w-full'
  if (prefix || suffix) {
    return (
      <div className={cn(FIELD_BOX, widthClass, rest.disabled && 'cursor-not-allowed bg-surface-hover', className)}>
        {prefix && <span className="shrink-0 text-ink-3">{prefix}</span>}
        <input
          ref={ref}
          className="h-full min-w-0 flex-1 border-0 bg-transparent text-[13px] text-ink-1 outline-none placeholder:text-ink-5 disabled:cursor-not-allowed"
          {...rest}
        />
        {suffix}
      </div>
    )
  }
  return <input ref={ref} className={cn('pm-input', widthClass, className)} {...rest} />
})

export default Input

export const Textarea = forwardRef(function Textarea({ className, ...rest }, ref) {
  return (
    <textarea
      ref={ref}
      className={cn(
        'resize-y rounded-[5px] border border-line-1 bg-surface-card px-2.5 py-2 text-[13px] leading-[22px] text-ink-1 placeholder:text-ink-5 ' +
          'transition-[border-color,box-shadow] duration-150 hover:border-[#b5bfce] focus:border-brand-500 focus:shadow-[0_0_0_2px_rgba(31,111,255,0.12)] focus:outline-none',
        !hasCustomWidth(className) && 'w-full',
        className
      )}
      {...rest}
    />
  )
})

export function SearchInput({ value, onChange, placeholder = '搜索', className, onClear, ...rest }) {
  return (
    <div className={cn(FIELD_BOX, hasCustomWidth(className) ? '' : 'w-full', 'px-2.5', className)}>
      <Search size={15} strokeWidth={1.9} className="shrink-0 text-ink-3" />
      <input
        value={value}
        onChange={(e) => onChange?.(e.target.value)}
        placeholder={placeholder}
        className="h-full min-w-0 flex-1 bg-transparent text-[13px] text-ink-1 outline-none placeholder:text-ink-5"
        {...rest}
      />
      {value && (
        <button
          className="rounded-[4px] p-0.5 text-ink-3 transition-colors duration-150 hover:bg-surface-hover hover:text-ink-1"
          onClick={() => {
            onChange?.('')
            onClear?.()
          }}
          aria-label="清空"
        >
          <X size={13} />
        </button>
      )}
    </div>
  )
}