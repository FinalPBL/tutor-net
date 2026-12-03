import { useEffect, useId, useRef } from 'react'
import { CloseIcon } from '@/shared/ui/icons'
import { ICON_ACTION_CLASS } from '@/shared/ui/interactionTokens'

const DIALOG_WIDTHS = Object.freeze({ sm: 'max-w-sm', lg: 'max-w-xl' })

export function Dialog({ open, title, onClose, children, size = 'lg', busy = false, className = '', closeOnBackdrop = false, lockScroll = false, footer = null }) {
  const dialogRef = useRef(null)
  const backdropPointer = useRef(false)
  const titleId = useId()
  useEffect(() => {
    const dialog = dialogRef.current
    if (!open) return
    const trigger = dialog.ownerDocument.activeElement
    dialog.showModal()
    return () => {
      dialog.close()
      trigger?.focus()
    }
  }, [open])
  useEffect(() => {
    if (!open || !lockScroll) return
    const { body, documentElement } = dialogRef.current.ownerDocument
    const { overflow, paddingRight } = body.style
    const view = dialogRef.current.ownerDocument.defaultView
    const scrollbarWidth = view.innerWidth - documentElement.clientWidth
    if (scrollbarWidth > 0) body.style.paddingRight = `${parseFloat(view.getComputedStyle(body).paddingRight) + scrollbarWidth}px`
    body.style.overflow = 'hidden'
    return () => {
      body.style.overflow = overflow
      body.style.paddingRight = paddingRight
    }
  }, [open, lockScroll])
  const isBackdrop = event => {
    if (event.target !== event.currentTarget) return false
    const rect = event.currentTarget.getBoundingClientRect()
    return event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom
  }
  return (
    <dialog ref={dialogRef} hidden={!open} aria-labelledby={titleId} aria-busy={busy}
      onPointerDown={event => { backdropPointer.current = isBackdrop(event) }}
      onClick={event => { if (closeOnBackdrop && !busy && backdropPointer.current && isBackdrop(event)) onClose() }}
      onCancel={event => { event.preventDefault(); if (!busy) onClose() }}
      className={`m-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] ${footer ? 'flex flex-col overflow-hidden' : 'overflow-y-auto'} rounded-xl bg-white p-5 shadow-xl backdrop:bg-black/40 ${DIALOG_WIDTHS[size]} ${className}`}>
      <div className="mb-4 flex shrink-0 items-center justify-between gap-3">
        <h2 id={titleId} className="min-w-0 break-words text-lg font-semibold leading-snug text-stone-900">{title}</h2>
        <button type="button" disabled={busy} aria-label="Close dialog" title="Close"
          onClick={onClose} className={`${ICON_ACTION_CLASS} text-stone-500 hover:bg-stone-100`}>
          <CloseIcon className="h-5 w-5" />
        </button>
      </div>
      {footer ? <><div className="min-h-0 overflow-y-auto overscroll-contain">{children}</div><div className="mt-4 shrink-0 border-t border-stone-200 pt-3">{footer}</div></> : children}
    </dialog>
  )
}
