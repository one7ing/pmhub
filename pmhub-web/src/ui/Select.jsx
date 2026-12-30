import { Fragment } from 'react'
import {
  Listbox,
  ListboxButton,
  ListboxOption,
  ListboxOptions,
  Transition,
  Combobox as HCombobox,
  ComboboxInput as HComboboxInput,
  ComboboxOptions as HComboboxOptions,
  ComboboxOption as HComboboxOption,
} from '@headlessui/react'
import { Check, ChevronDown, Loader2 } from 'lucide-react'
import { cn } from '@/lib/cn'

/**
 * 下拉选择（Headless UI Listbox）
 * options: [{ label, value, disabled, dot }]
 */
export default function Select({
  value,
  onChange,
  options = [],
  placeholder = '请选择',
  clearable = true,
  size = 'md',
  className,
  buttonClassName,
  disabled,
  renderValue,
}) {
  const selected = options.find((o) => String(o.value) === String(value))

  return (
    <Listbox
      value={value ?? null}
      onChange={(v) => onChange?.(v)}
      disabled={disabled}
      by={(a, b) => String(a) === String(b)}
    >
      <div className={cn('relative', className)}>
        <ListboxButton
          className={cn(
            'flex w-full items-center justify-between gap-2 rounded-[5px] border border-line-1 bg-surface-card px-2.5 text-left text-[13px] text-ink-1 ' +
              'transition-[border-color,box-shadow] duration-150 hover:border-[#b5bfce] focus-ring ' +
              'data-[open]:border-brand-500 data-[open]:shadow-[0_0_0_2px_rgba(31,111,255,0.12)]',
            size === 'sm' ? 'h-7' : 'h-[32px]',
            disabled ? 'cursor-not-allowed bg-surface-hover text-ink-4' : '',
            !selected && !disabled ? 'text-ink-5' : '',
            buttonClassName
          )}
        >
          <span className="truncate">
            {selected ? renderValue?.(selected) ?? selected.label : placeholder}
          </span>
          <ChevronDown size={14} strokeWidth={1.9} className="shrink-0 text-ink-3 transition-transform duration-200" />
        </ListboxButton>

        {clearable && selected && !disabled && (
          <button
            type="button"
            onClick={(e) => {
              e.preventDefault()
              onChange?.(null)
            }}
            className="absolute right-6 top-1/2 -translate-y-1/2 rounded-[4px] p-0.5 text-ink-4 transition-colors duration-150 hover:bg-surface-hover hover:text-ink-1"
            aria-label="清空"
          >
            <svg width="12" height="12" viewBox="0 0 12 12" fill="none">
              <path d="M2.5 2.5l7 7M9.5 2.5l-7 7" stroke="currentColor" strokeWidth="1.3" />
            </svg>
          </button>
        )}

        <Transition
          as={Fragment}
          enter="transition duration-150 ease-out"
          enterFrom="opacity-0 -translate-y-1"
          enterTo="opacity-100 translate-y-0"
          leave="transition duration-100 ease-in"
          leaveFrom="opacity-100"
          leaveTo="opacity-0"
        >
          {/* Headless UI 的 anchor 会用内联 max-height 覆盖 max-h-* 类，这里通过它读取的 CSS 变量限制高度并交给内部滚动 */}
          <ListboxOptions
            anchor="bottom start"
            className="z-[200] mt-1.5 max-h-60 w-[var(--button-width)] min-w-[120px] overflow-auto overscroll-contain rounded-[11px] border border-line-2 bg-surface-card p-1.5 shadow-pop [--anchor-max-height:240px] focus:outline-none"
          >
            {options.length === 0 && (
              <div className="px-3 py-6 text-center text-xs text-ink-3">暂无选项</div>
            )}
            {options.map((o, idx) => (
              <ListboxOption
                key={`${String(o.value ?? 'option')}-${idx}`}
                value={o.value}
                disabled={o.disabled}
                className={({ focus, selected: sel }) =>
                  cn(
                    'flex h-8 cursor-pointer items-center gap-2 rounded-[7px] px-2.5 text-[13px] transition-colors duration-100',
                    focus ? 'bg-surface-hover' : '',
                    sel ? 'font-medium text-brand-500' : 'text-ink-1',
                    o.disabled && 'cursor-not-allowed text-ink-5'
                  )
                }
              >
                {o.dot && (
                  <span className={cn('h-2 w-2 shrink-0 rounded-full', o.dot)} />
                )}
                <span className="flex-1 truncate">{o.label}</span>
                {selected === o && (
                  <Check size={14} strokeWidth={2} className="text-brand-500" />
                )}
              </ListboxOption>
            ))}
          </ListboxOptions>
        </Transition>
      </div>
    </Listbox>
  )
}

/** 可搜索下拉（异步/本地过滤），常用于选人、选项目 */
export function Combobox({
  value,
  onChange,
  options = [],
  placeholder = '搜索…',
  loading,
  className,
  onQueryChange,
  renderOption,
  displayValue = (v) => v?.label ?? '',
}) {
  return (
    <HCombobox value={value} onChange={onChange} by={(a, b) => String(a?.value) === String(b?.value)}>
      <div className={cn('relative', className)}>
        <HComboboxInput
          className="pm-input w-full pr-7"
          placeholder={placeholder}
          displayValue={displayValue}
          onChange={(e) => onQueryChange?.(e.target.value)}
        />
        {loading ? (
          <Loader2 size={14} className="absolute right-2.5 top-1/2 -translate-y-1/2 animate-spin text-ink-3" />
        ) : (
          <ChevronDown size={14} className="absolute right-2.5 top-1/2 -translate-y-1/2 text-ink-3" />
        )}
        <Transition
          as={Fragment}
          enter="transition duration-150 ease-out"
          enterFrom="opacity-0 -translate-y-1"
          enterTo="opacity-100 translate-y-0"
          leave="transition duration-100 ease-in"
          leaveFrom="opacity-100"
          leaveTo="opacity-0"
        >
          <HComboboxOptions className="absolute z-[200] mt-1.5 max-h-56 w-full overflow-auto rounded-[8px] border border-line-3 bg-surface-card p-1 shadow-pop focus:outline-none">
            {options.length === 0 && (
              <div className="px-3 py-6 text-center text-xs text-ink-3">无匹配结果</div>
            )}
            {options.map((o, idx) => (
              <HComboboxOption
                key={`${String(o.value ?? 'option')}-${idx}`}
                value={o}
                className={({ focus }) =>
                  cn(
                    'flex h-8 cursor-pointer items-center gap-2 rounded-[4px] px-2.5 text-sm text-ink-1 transition-colors duration-100',
                    focus ? 'bg-surface-hover' : ''
                  )
                }
              >
                {renderOption ? renderOption(o) : o.label}
              </HComboboxOption>
            ))}
          </HComboboxOptions>
        </Transition>
      </div>
    </HCombobox>
  )
}