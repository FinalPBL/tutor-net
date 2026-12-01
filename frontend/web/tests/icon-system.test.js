import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import * as Icons from '@/shared/ui/icons'
import { Chip, Dialog, SaveButton, PostHeader } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const render = (Component, props = {}) => renderToStaticMarkup(React.createElement(Component, props))

test.each(Object.entries(Icons).filter(([name]) => name !== 'GoogleIcon'))('%s is a decorative outline SVG with the shared stroke', (_, Icon) => {
  const markup = render(Icon)
  for (const attribute of ['viewBox="0 0 24 24"', 'fill="none"', 'stroke="currentColor"', 'stroke-width="1.8"', 'stroke-linecap="round"', 'stroke-linejoin="round"', 'aria-hidden="true"', 'focusable="false"']) expect(markup).toContain(attribute)
})
test.each([['navigation', 'h-6 w-6'], ['button', 'h-5 w-5'], ['small', 'h-4 w-4']])('semantic size %s keeps the expected footprint', (size, className) => {
  expect(render(Icons.CloseIcon, { size })).toContain('class="' + className + '"')
})
test('explicit icon sizing keeps existing larger and compact uses intact', () => {
  expect(render(Icons.MessageIcon, { className: 'h-7 w-7' })).toContain('class="h-7 w-7"')
  expect(render(Icons.ClockIcon, { className: 'h-3.5 w-3.5' })).toContain('class="h-3.5 w-3.5"')
})
test('navbar uses the same 24px icons and exposes active route on the button', () => {
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: ['/messaging'] }, React.createElement(AppHeader)))
  expect(markup.match(/class="h-6 w-6"/g)).toHaveLength(6) // Home, My Network, My Requests, My Learning, Messaging, Notifications
  expect(markup).toContain('aria-label="Messaging" aria-current="page"')
  expect(markup).toContain('bg-primary/10 text-primary')
  expect(markup).toContain('focus-visible:outline-primary')
})
test('removal icon shares the dialog close shape while actions keep accessible names', () => {
  const chip = render(Chip, { value: 'Math', onRemove: () => {}, children: 'Math' })
  const dialog = render(Dialog, { open: true, busy: true, title: 'Example', onClose: () => {} })
  const close = '<path d="M6 6l12 12M18 6L6 18"'
  expect(chip).toContain(close)
  expect(chip).toContain('aria-label="Remove filter: Math"')
  expect(dialog).toContain(close)
  expect(dialog).toContain('disabled="" aria-label="Close dialog"')
  expect(dialog).toContain('disabled:opacity-50')
})
test('filled bookmark is reserved for saved state with a non-color accessible signal', () => {
  const saved = render(SaveButton, { saved: true })
  const unsaved = render(SaveButton, { saved: false })
  expect(saved).toContain('fill-current')
  expect(saved).toContain('aria-pressed="true"')
  expect(saved).toContain('aria-label="Unsave"')
  expect(unsaved).not.toContain('fill-current')
  expect(unsaved).toContain('aria-pressed="false"')
})
test('shared header icon actions have keyboard focus and hover feedback', () => {
  const markup = render(PostHeader, { author: { name: 'Mai', initials: 'MT' }, onDismiss: () => {} })
  expect(markup).toContain('aria-label="More options"')
  expect(markup).toContain('aria-label="Hide post"')
  expect(markup.match(/hover:bg-stone-100 hover:text-primary focus-visible:outline-2/g)).toHaveLength(2)
})
