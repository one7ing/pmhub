import { Fragment } from 'react'
import { Dialog, DialogPanel, DialogTitle, Transition, TransitionChild } from '@headlessui/react'
import { X } from 'lucide-react'
import { cn } from '@/lib/cn'
import Button from './Button'

/** 通用弹窗：10px 圆角、无生硬分隔线，靠留白与浮层阴影分层 */
export default function Modal({
  open,
  onClose,
  title,
  subtitle,
  children,
  footer,
  width = 520,
  className,
  bodyClassName,
  closeOnOverlay = true,
  hideClose = false,
}) {
  if (!open) return null

  return (
    <Transition appear show={open} as={Fragment}>
      <Dialog onClose={closeOnOverlay ? onClose : () => {}} className="relative z-[1000]">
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

        <div className="fixed inset-0 flex items-start justify-center overflow-y-auto p-6 sm:items-center">
          <TransitionChild
            as={Fragment}
            enter="ease-out duration-[240ms]"
            enterFrom="opacity-0 translate-y-2 scale-[0.97]"
            enterTo="opacity-100 translate-y-0 scale-100"
            leave="ease-in duration-150"
            leaveFrom="opacity-100 translate-y-0 scale-100"
            leaveTo="opacity-0 translate-y-1 scale-[0.98]"
          >
            <DialogPanel
              className={cn(
                'w-full overflow-hidden rounded-[6px] border border-line-2 bg-surface-card shadow-modal',
                className
              )}
              style={{ maxWidth: width }}
            >
              {title && (
                <div className="flex items-start justify-between gap-4 px-5 pb-3 pt-4">
                  <div className="min-w-0">
                    <DialogTitle className="truncate text-[16px] font-semibold leading-6 text-ink-0">{title}</DialogTitle>
                    {subtitle && <p className="mt-1 text-xs leading-5 text-ink-3">{subtitle}</p>}
                  </div>
                  {!hideClose && (
                    <button
                      onClick={onClose}
                      className="-mr-1.5 -mt-0.5 rounded-[8px] p-1.5 text-ink-3 transition-colors duration-150 hover:bg-surface-hover hover:text-ink-1"
                      aria-label="关闭"
                    >
                      <X size={18} strokeWidth={1.9} />
                    </button>
                  )}
                </div>
              )}
              <div className={cn('max-h-[calc(100vh-200px)] overflow-y-auto px-5 pb-4 pt-1', bodyClassName)}>
                {children}
              </div>
              {footer !== undefined ? (
                <div className="flex items-center justify-end gap-2 border-t border-line-2 bg-surface-header px-5 py-3">
                  {footer}
                </div>
              ) : null}
            </DialogPanel>
          </TransitionChild>
        </div>
      </Dialog>
    </Transition>
  )
}

/** 二次确认 */
export function ConfirmModal({
  open,
  onClose,
  onConfirm,
  title = '确认操作',
  content,
  danger,
  confirmText = '确定',
}) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      width={420}
      footer={
        <>
          <Button variant="default" onClick={onClose}>
            取消
          </Button>
          <Button
            variant={danger ? 'danger' : 'primary'}
            onClick={() => {
              onConfirm?.()
              onClose?.()
            }}
          >
            {confirmText}
          </Button>
        </>
      }
    >
      <p className="pb-1 pt-1 text-sm leading-6 text-ink-2">{content}</p>
    </Modal>
  )
}