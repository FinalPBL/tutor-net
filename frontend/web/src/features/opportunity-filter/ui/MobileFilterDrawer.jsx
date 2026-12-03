import { useEffect, useRef } from 'react'

// Native modal dialog keeps the rest of the document inert without changing the sheet.
export function MobileFilterDrawer({ children, onClose }) {
  const ref = useRef(null)
  useEffect(() => {
    const dialog = ref.current
    const trigger = dialog.ownerDocument.activeElement
    dialog.showModal()
    dialog.querySelector('button:not(:disabled), input:not(:disabled), select:not(:disabled)')?.focus()
    return () => {
      dialog.close()
      if (trigger?.isConnected) trigger.focus()
    }
  }, [])

  function keepFocus(event) {
    if (event.key !== 'Tab') return
    const controls = [...ref.current.querySelectorAll('button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), a[href], [tabindex="0"]')]
      .filter(node => node.getClientRects().length > 0)
    const first = controls[0]
    const last = controls.at(-1)
    const active = ref.current.ownerDocument.activeElement
    if (!first) { event.preventDefault(); ref.current.focus() }
    else if (event.shiftKey && (active === first || active === ref.current)) { event.preventDefault(); last.focus() }
    else if (!event.shiftKey && (active === last || active === ref.current)) { event.preventDefault(); first.focus() }
  }

  return <dialog ref={ref} tabIndex={-1} aria-label="Filters" aria-modal="true"
    onKeyDown={keepFocus}
    onCancel={event => { event.preventDefault(); onClose() }}
    onClick={event => { if (event.target === event.currentTarget) onClose() }}
    className="fixed inset-0 m-0 h-dvh max-h-none w-full max-w-none border-0 bg-transparent p-0 text-inherit backdrop:bg-black/30">
    <div className="absolute inset-x-0 bottom-0 max-h-[85vh] rounded-t-2xl bg-white p-4">
      {children}
    </div>
  </dialog>
}
