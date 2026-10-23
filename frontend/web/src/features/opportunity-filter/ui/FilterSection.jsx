// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { ChevronDownIcon } from '@/shared/ui'

export function FilterSection({ id, title, count = 0, open, onToggle, children, showDivider = true }) {
  return (
    <section id={id} className={`py-3 ${showDivider ? 'border-t border-stone-200' : ''}`}>
      <button
        type="button"
        aria-expanded={open}
        aria-controls={`${id}-content`}
        onClick={onToggle}
        className={`flex w-full items-center justify-between gap-2 text-left ${FILTER_CONTROL_TOKENS.sectionTitle} font-semibold text-stone-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}
      >
        <span>{title}</span>
        <span className="flex items-center gap-2">
          {count > 0 && <span className="inline-flex min-w-5 items-center justify-center rounded-full bg-primary/10 px-1.5 text-[11px] text-primary">{count}</span>}
          <ChevronDownIcon className={`h-4 w-4 transition-transform ${open ? 'rotate-180' : ''}`} />
        </span>
      </button>
      {open && <div id={`${id}-content`} className="mt-3">{children}</div>}
    </section>
  )
}
