import { Fragment } from 'react'
import { Dialog, DialogPanel, Transition, TransitionChild } from '@headlessui/react'
import { X } from 'lucide-react'
import { cn } from '@/lib/cn'

/** 右侧抽屉，任务详情 / 新建项目都用它 */
export default function Drawer({ open, onClose, title, subtitle, children, footer, width = 560, className }) {
  return (
    <Transition show={open} as={Fragment}>
      <Dialog onClose={onClose} className="relative z-[900]">
        <TransitionChild
          as={Fragment}
          enter="ease-out duration-200"
          enterFrom="opacity-0"
          enterTo="opacity-100"
          leave="ease-in duration-150"
          leaveFrom="opacity-100"
          leaveTo="opacity-0"
        >
          <div className="fixed inset-0 bg-black/40" />
        </TransitionChild>

        <div className="fixed inset-y-0 right-0 flex max-w-full">
          <TransitionChild
            as={Fragment}
            enter="ease-out duration-[240ms]"
            enterFrom="translate-x-full"
            enterTo="translate-x-0"
            leave="ease-in duration-200"
            leaveFrom="translate-x-0"
            leaveTo="translate-x-full"
          >
            <DialogPanel
              className={cn('flex h-full flex-col border-l border-line-2 bg-surface-card shadow-drawer', className)}
              style={{ width, maxWidth: '100vw' }}
            >
              <div className="flex h-[52px] shrink-0 items-center justify-between gap-3 border-b border-line-2 px-5">
                <div className="min-w-0">
                  <h2 className="truncate text-[16px] font-semibold text-ink-0">{title}</h2>
                  {subtitle && <div className="mt-0.5 truncate text-xs text-ink-3">{subtitle}</div>}
                </div>
                <button
                  onClick={onClose}
                  className="-mr-1 rounded-[8px] p-1.5 text-ink-3 transition-colors duration-150 hover:bg-surface-hover hover:text-ink-1"
                  aria-label="关闭"
                >
                  <X size={18} strokeWidth={1.9} />
                </button>
              </div>
              <div className="min-h-0 flex-1 overflow-y-auto bg-surface-card px-5 py-4">{children}</div>
              {footer && (
                <div className="flex h-[52px] shrink-0 items-center justify-end gap-2 border-t border-line-2 bg-surface-header px-5">
                  {footer}
                </div>
              )}
            </DialogPanel>
          </TransitionChild>
        </div>
      </Dialog>
    </Transition>
  )
}