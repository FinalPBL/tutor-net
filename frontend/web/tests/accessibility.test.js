import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { readFileSync } from 'node:fs'
import { PillButton, TextField, TextAreaField, OpportunityActionButton } from '@/shared/ui'
import { FeedTabs } from '@/widgets/home-feed/ui/FeedTabs'
import { MyApplicationsPage } from '@/pages/my-applications'
import { PlaceholderPage } from '@/pages/placeholder'
import { YourApplications } from '@/widgets/home-sidebar/ui/YourApplications'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { seededClient, signIn, withClient } from './fixtures/marketplaceSession'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const render = (Component, props = {}) => renderToStaticMarkup(React.createElement(Component, props))
const page = (Component, props) => renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(Component, props)))

test.each(['outline', 'solid'])('PillButton %s keeps geometry and supports focus/disabled/native busy state', variant => {
  const markup = render(PillButton, { variant, disabled: true, 'aria-busy': true, children: 'Sending…' })
  expect(markup).toContain('px-3 py-1 text-sm')
  expect(markup).toContain('focus-visible:outline-primary')
  expect(markup).toContain('disabled=""')
  expect(markup).toContain('aria-busy="true"')
  expect(markup).toContain('Sending…')
})
test('opportunity button preserves disabled action while adding keyboard focus', () => {
  const markup = render(OpportunityActionButton, { action: { type: 'button', label: 'Closed', variant: 'muted', disabled: true } })
  expect(markup).toContain('disabled=""')
  expect(markup).toContain('focus-visible:outline-primary')
  expect(markup).toContain('px-3 py-1 text-xs')
})
test.each([TextField, TextAreaField])('%s connects labels, external descriptions and its active hint/error', Field => {
  const hinted = render(Field, { id: 'explicit-field', label: 'Message', hint: 'Helpful hint', 'aria-describedby': 'external' })
  const description = hinted.match(/aria-describedby="([^"]+)"/)[1].split(' ')
  expect(hinted).toContain('for="explicit-field"')
  expect(hinted).toContain('id="explicit-field"')
  expect(description[0]).toBe('external')
  expect(hinted).toContain('id="' + description[1] + '"')
  expect(hinted).toContain('aria-invalid="false"')
  const invalid = render(Field, { label: 'Message', hint: 'Hidden hint', error: 'Required', 'aria-describedby': 'external', 'aria-invalid': false })
  const errorId = invalid.match(/aria-describedby="external ([^"]+)"/)[1]
  expect(invalid).toContain('id="' + errorId + '"')
  expect(invalid).toContain('aria-invalid="true"')
  expect(invalid).not.toContain('Hidden hint')
})
test.each([TextField, TextAreaField])('%s generates unique field IDs and respects caller validation', Field => {
  const markup = renderToStaticMarkup(React.createElement('div', null,
    React.createElement(Field, { label: 'First', hint: 'One' }),
    React.createElement(Field, { label: 'Second', error: 'Two' })))
  const ids = [...markup.matchAll(/\bid="([^"]+)"/g)].map(match => match[1])
  expect(new Set(ids).size).toBe(ids.length)
  const labels = [...markup.matchAll(/for="([^"]+)"/g)].map(match => match[1])
  expect(labels).toHaveLength(2)
  for (const id of labels) expect(ids).toContain(id)
  expect(render(Field, { label: 'Validated elsewhere', 'aria-invalid': true })).toContain('aria-invalid="true"')
})
test('feed tabs expose one keyboard stop and control their content panel', () => {
  const markup = render(FeedTabs, { selectedTab: 'all', panelId: 'feed-panel', onChange: () => {} })
  expect(markup.match(/tabindex="0"/g)).toHaveLength(1)
  expect(markup.match(/aria-controls="feed-panel"/g)).toHaveLength(3)
})
test('Applications tabs use tab state without redundant pressed semantics', () => {
  signIn(['TUTOR'])
  const markup = renderToStaticMarkup(withClient(seededClient(), React.createElement(MemoryRouter, null, React.createElement(MyApplicationsPage))))
  const tabs = [...markup.matchAll(/<button[^>]*role="tab"[^>]*>/g)].map(match => match[0])
  expect(tabs).toHaveLength(4)
  expect(tabs.filter(tab => tab.includes('tabindex="0"'))).toHaveLength(1)
  expect(tabs.every(tab => !tab.includes('aria-pressed'))).toBe(true)
  expect(markup).toContain('role="tabpanel"')
})
test.each([['ArrowRight', 0, 1], ['ArrowLeft', 0, 2], ['Home', 2, 0], ['End', 0, 2]])('%s moves focus and activates through the existing click handler', (key, index, next) => {
  const tabs = Array.from({ length: 3 }, () => ({ focus: vi.fn(), click: vi.fn() }))
  const event = { key, currentTarget: { querySelectorAll: () => tabs }, target: { closest: () => tabs[index] }, preventDefault: vi.fn() }
  handleTabKeyDown(event)
  expect(event.preventDefault).toHaveBeenCalledOnce()
  expect(tabs[next].focus).toHaveBeenCalledOnce()
  expect(tabs[next].click).toHaveBeenCalledOnce()
})
test('unrelated or modified keys do not activate a tab', () => {
  for (const props of [{ key: 'Tab' }, { key: 'ArrowRight', ctrlKey: true }]) {
    const event = { ...props, preventDefault: vi.fn() }
    handleTabKeyDown(event)
    expect(event.preventDefault).not.toHaveBeenCalled()
  }
})
test('navigation CTAs are anchors with their existing styling and no nested buttons', () => {
  for (const [Component, props, label, href] of [
    [PlaceholderPage, { title: 'Notifications' }, 'Back to Home', '/'],
    [YourApplications, { applications: [] }, 'View all applications', '/my-applications'],
  ]) {
    const markup = page(Component, props)
    const link = [...markup.matchAll(/<a\b[^>]*>[\s\S]*?<\/a>/g)].map(match => match[0]).find(item => item.includes(label))
    expect(link).toBeTruthy()
    expect(link).not.toContain('<button')
    expect(link).toContain('rounded-full')
    expect(link).toContain('focus-visible:outline-primary')
    expect(link).toContain('href="' + href + '"')
  }
})
test('reduced-motion rule is outside container queries and preserves default animation rules', () => {
  const css = readFileSync(new URL('../src/app/index.css', import.meta.url), 'utf8')
  const start = css.indexOf('@media (prefers-reduced-motion: reduce)')
  const prefix = css.slice(0, start)
  expect(prefix.split('{').length - prefix.split('}').length).toBe(0)
  expect(css).toContain('animation: feed-content-enter 220ms ease-out')
  expect(css.slice(start)).toContain('animation: none')
})

test('disabled password input also disables its named visibility control', () => {
  const markup = render(TextField, { label: 'Password', type: 'password', disabled: true })
  expect(markup).toContain('aria-label="Show password"')
  expect(markup.match(/disabled=""/g)).toHaveLength(2)
})
