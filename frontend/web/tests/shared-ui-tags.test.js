import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MetaTag, StatusBadge } from '@/shared/ui'
import { OfferStatusBadge } from '@/shared/ui/atoms/OfferStatusBadge'
import { RequestStatusBadge } from '@/shared/ui/atoms/RequestStatusBadge'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const Icon = props => React.createElement('svg', props)

test('StatusBadge provides shared badge styling and forwards status semantics', () => {
  const markup = renderToStaticMarkup(React.createElement(StatusBadge, {
    Icon, role: 'status', 'data-status': 'OPEN',
  }, 'Open'))

  expect(markup).toContain('role="status"')
  expect(markup).toContain('data-status="OPEN"')
  expect(markup).toContain('rounded-full')
  expect(markup).toContain('aria-hidden="true"')
  expect(markup).toContain('>Open</span>')
})

test('MetaTag renders compact metadata with an optional decorative icon', () => {
  const markup = renderToStaticMarkup(React.createElement(MetaTag, { Icon }, 'Subject: Mathematics'))

  expect(markup).toContain('rounded-md')
  expect(markup).toContain('aria-hidden="true"')
  expect(markup).toContain('Subject: Mathematics')
})

test('request and offer badges retain their existing status labels', () => {
  const request = renderToStaticMarkup(React.createElement(RequestStatusBadge, { status: 'CLOSED' }))
  const offer = renderToStaticMarkup(React.createElement(OfferStatusBadge, { status: 'PENDING' }))

  expect(request).toContain('data-request-status="CLOSED"')
  expect(request).toContain('Matched')
  expect(offer).toContain('role="status"')
  expect(offer).toContain('Pending')
})
