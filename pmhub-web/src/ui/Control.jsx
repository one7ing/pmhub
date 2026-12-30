import { Switch as HSwitch } from '@headlessui/react'
import { Check } from 'lucide-react'
import { cn } from '@/lib/cn'

export function Switch({ checked, onChange, disabled, size = 'md', className, label }) {
  const on = !!checked
  return (
    <span className={cn('inline-flex items-center gap-2', className)}>
      <HSwitch
        checked={on}
        onChange={onChange}
        disabled={disabled}
        className={cn(
          'relative inline-flex shrink-0 items-center rounded-full transition-colors duration-200 focus-ring',
          size === 'sm' ? 'h-4 w-8' : 'h-5 w-9',
          on ? 'bg-brand-500' : 'bg-line-1',
          disabled && 'cursor-not-allowed opacity-60'
        )}
      >
        <span
          className={cn(
            'absolute rounded-full bg-white shadow-[0_1px_2px_rgba(45,45,46,0.25)] transition-transform duration-200 ease-out',
            size === 'sm' ? (on ? 'translate-x-4' : 'translate-x-0.5') : on ? 'translate-x-[18px]' : 'translate-x-0.5'
          )}
          style={size === 'sm' ? { height: 14, width: 14 } : { height: 18, width: 18 }}
        />
      </HSwitch>
      {label && <span className="text-sm text-ink-2">{label}</span>}
    </span>
  )
}

export function Checkbox({ checked, onChange, indeterminate, label, disabled, className }) {
  return (
    <label className={cn('inline-flex cursor-pointer select-none items-center gap-2', disabled && 'cursor-not-allowed opacity-60', className)}>
      <button
        type="button"
        role="checkbox"
        aria-checked={!!checked}
        disabled={disabled}
        onClick={() => onChange?.(indeterminate ? true : !checked)}
        className={cn(
          'flex h-4 w-4 shrink-0 items-center justify-center rounded-[4px] border transition-colors duration-150 focus-ring',
          checked || indeterminate
            ? 'border-brand-500 bg-brand-500 text-white'
            : 'border-line-1 bg-surface-card hover:border-brand-500'
        )}
      >
        {indeterminate ? (
          <span className="h-[2px] w-[7px] bg-white" />
        ) : (
          checked && <Check size={11} strokeWidth={2.8} />
        )}
      </button>
      {label && <span className="text-sm text-ink-2">{label}</span>}
    </label>
  )
}

export function Radio({ checked, onChange, label, disabled }) {
  return (
    <label className={cn('inline-flex cursor-pointer items-center gap-2', disabled && 'opacity-60')}>
      <button
        type="button"
        role="radio"
        aria-checked={!!checked}
        disabled={disabled}
        onClick={() => onChange?.()}
        className={cn(
          'flex h-4 w-4 items-center justify-center rounded-full border transition-colors duration-150 focus-ring',
          checked ? 'border-brand-500' : 'border-line-1 bg-surface-card hover:border-brand-500'
        )}
      >
        {checked && <span className="h-[7px] w-[7px] rounded-full bg-brand-500" />}
      </button>
      {label && <span className="text-sm text-ink-2">{label}</span>}
    </label>
  )
}
