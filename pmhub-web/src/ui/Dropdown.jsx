import { Fragment } from 'react'
import { Menu as HMenu, MenuButton, MenuItem, MenuItems, Transition } from '@headlessui/react'
import { Check } from 'lucide-react'
import { cn } from '@/lib/cn'
import ElIcon from './ElIcon'

/**
 * 下拉菜单（Headless UI Menu）
 * <Dropdown button={<Button/>} items={[{label, icon, onClick, danger, disabled, checked, divider}]} />
 */
export default function Dropdown({ button, items = [], className, menuClassName, align = 'left' }) {
  return (
    <HMenu as="div" className={cn('relative', className)}>
      <MenuButton as={Fragment}>{button}</MenuButton>
      <Transition
        as={Fragment}
        enter="transition duration-150 ease-out"
        enterFrom="opacity-0 -translate-y-1 scale-[0.98]"
        enterTo="opacity-100 translate-y-0 scale-100"
        leave="transition duration-100 ease-in"
        leaveFrom="opacity-100"
        leaveTo="opacity-0"
      >
        <MenuItems
          anchor={align === 'right' ? 'bottom end' : 'bottom start'}
          className={cn(
            'z-[300] min-w-[160px] origin-top rounded-[11px] border border-line-2 bg-surface-card p-1.5 shadow-pop focus:outline-none',
            menuClassName
          )}
        >
          {items.map((it, i) =>
            it.divider ? (
              <div key={`d${i}`} className="my-1 h-px bg-line-3" />
            ) : (
              <MenuItem key={it.key ?? i} disabled={it.disabled} as="div">
                {({ focus }) => (
                  <button
                    type="button"
                    disabled={it.disabled}
                    onClick={it.onClick}
                    className={cn(
                      'flex h-8 w-full items-center gap-2 rounded-[7px] px-2.5 text-left text-[13px] transition-colors duration-100',
                      focus && !it.disabled && 'bg-surface-hover',
                      it.danger ? 'text-danger' : 'text-ink-1',
                      it.disabled && 'cursor-not-allowed text-ink-5'
                    )}
                  >
                    {it.iconName ? (
                      <ElIcon name={it.iconName} size={14} className={it.danger ? 'text-danger' : 'text-ink-3'} />
                    ) : (
                      it.icon && <it.icon size={15} strokeWidth={1.9} className={it.danger ? 'text-danger' : 'text-ink-3'} />
                    )}
                    <span className="flex-1 truncate">{it.label}</span>
                    {it.checked && <Check size={14} className="text-brand-500" />}
                    {it.extra && <span className="text-xs text-ink-3">{it.extra}</span>}
                  </button>
                )}
              </MenuItem>
            )
          )}
        </MenuItems>
      </Transition>
    </HMenu>
  )
}