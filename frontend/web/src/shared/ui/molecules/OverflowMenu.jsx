// eslint-disable-next-line no-unused-vars
import React, { useEffect, useId, useRef, useState } from 'react'
import { MoreIcon } from '@/shared/ui/icons'

export function OverflowMenu({ label = 'More options', items }) {
  const [open, setOpen] = useState(false)
  const ref = useRef(null)
  const trigger = useRef(null)
  const id = useId()
  const close = () => { setOpen(false); trigger.current?.focus() }
  useEffect(() => {
    if (!open) return
    ref.current.querySelector('[role="menuitem"]:not(:disabled)')?.focus()
    const outside = event => { if (!ref.current?.contains(event.target)) setOpen(false) }
    const owner = ref.current.ownerDocument
    owner.addEventListener('pointerdown', outside)
    return () => owner.removeEventListener('pointerdown', outside)
  }, [open])
  const keyboard = event => {
    if (event.key === 'Escape') { event.preventDefault(); close(); return }
    if (event.key === 'Tab') { close(); return }
    if (!['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(event.key)) return
    event.preventDefault()
    const buttons = [...ref.current.querySelectorAll('[role="menuitem"]:not(:disabled)')]
    if (!buttons.length) return
    const index = buttons.indexOf(ref.current.ownerDocument.activeElement)
    buttons[event.key === 'Home' ? 0 : event.key === 'End' ? buttons.length - 1 : (index + (event.key === 'ArrowUp' ? -1 : 1) + buttons.length) % buttons.length]?.focus()
  }
  return <div ref={ref} className="relative" onKeyDown={keyboard}>
    <button ref={trigger} type="button" aria-label={label} title={label} aria-haspopup="menu" aria-expanded={open} aria-controls={open ? id : undefined} onClick={() => setOpen(value => !value)} onKeyDown={event => { if (['ArrowDown', 'ArrowUp'].includes(event.key)) { event.preventDefault(); setOpen(true) } }} className="inline-flex h-10 w-10 items-center justify-center rounded-lg text-stone-500 hover:bg-stone-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><MoreIcon className="h-5 w-5" /></button>
    {open && <div id={id} role="menu" aria-label={label} className="absolute right-0 top-full z-30 mt-1 min-w-40 max-w-[calc(100vw-2rem)] rounded-lg border border-stone-200 bg-white p-1 shadow-lg">
      {items.map(item => <button key={item.label} role="menuitem" type="button" disabled={item.disabled} onClick={() => { close(); item.onSelect() }} className="block w-full rounded-md px-3 py-2 text-left text-sm text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary disabled:opacity-50">{item.label}</button>)}
    </div>}
  </div>
}
