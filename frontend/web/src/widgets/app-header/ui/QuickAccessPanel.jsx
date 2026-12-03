// eslint-disable-next-line no-unused-vars
import React from 'react'
import { ExpandIcon } from '@/shared/ui'

const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

// Popover shell anchored under its header button: title, a button that opens the full page, the
// content (scrolls inside when long) and a "See all" footer. `style` places it (shared right-rail
// anchor, see rightRailAnchor): natural height, capped by the viewport.
export function QuickAccessPanel({ id, title, expandLabel, seeAllLabel, onOpenPage, toolbar, style, children }) {
  return (
    <section id={id} role="dialog" aria-label={title} style={style} data-quick-access=""
      className="account-dropdown z-40 flex flex-col rounded-2xl border border-stone-200 bg-white shadow-lg">
      <header className="flex items-center justify-between gap-2 px-4 pb-2 pt-3">
        <h2 className="text-lg font-semibold text-stone-900">{title}</h2>
        <button type="button" onClick={onOpenPage} aria-label={expandLabel} title={expandLabel}
          className={`inline-flex h-9 w-9 items-center justify-center rounded-full text-stone-600 hover:bg-stone-100 hover:text-primary ${FOCUS}`}>
          <ExpandIcon className="h-4 w-4" />
        </button>
      </header>
      {toolbar}
      <div className="min-h-0 flex-1 overflow-y-auto px-2 pb-2">{children}</div>
      <footer className="border-t border-stone-100 p-2">
        <button type="button" onClick={onOpenPage} className={`min-h-10 w-full rounded-lg text-sm font-semibold text-primary hover:bg-primary/5 ${FOCUS}`}>{seeAllLabel}</button>
      </footer>
    </section>
  )
}

export const quickRowClass = `flex w-full min-w-0 items-start gap-3 rounded-lg px-2 py-2 text-left hover:bg-stone-50 ${FOCUS}`
export const quickStateClass = 'px-2 py-6 text-center text-sm text-stone-500'
