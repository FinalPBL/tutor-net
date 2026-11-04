import { useEffect, useId, useRef } from 'react'
import { CloseIcon } from '@/shared/ui/icons'
import { ICON_ACTION_CLASS } from '@/shared/ui/interactionTokens'

const DIALOG_WIDTHS = Object.freeze({ sm: 'max-w-sm', lg: 'max-w-xl' })

export function Dialog({ open, title, onClose, children, size = 'lg', busy = false, className = '' }) {
  const dialogRef = useRef(null)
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
  return (
    <dialog ref={dialogRef} aria-labelledby={titleId} aria-busy={busy}
      onCancel={event => { event.preventDefault(); if (!busy) onClose() }}
      className={`m-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] overflow-y-auto rounded-xl bg-white p-5 shadow-xl backdrop:bg-black/40 ${DIALOG_WIDTHS[size]} ${className}`}>
      <div className="mb-4 flex items-center justify-between gap-3">
        <h2 id={titleId} className="min-w-0 break-words text-lg font-semibold leading-snug text-stone-900">{title}</h2>
        <button type="button" disabled={busy} aria-label="Close dialog" title="Close"
          onClick={onClose} className={`${ICON_ACTION_CLASS} text-stone-500 hover:bg-stone-100`}>
          <CloseIcon className="h-5 w-5" />
        </button>
      </div>
      {children}
    </dialog>
  )
}
