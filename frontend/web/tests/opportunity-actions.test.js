import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { getOffers, initializeOffers, isOpportunitySaved, toggleOpportunitySaved } from '@/entities/opportunity'
import { getFeedPosts } from '@/entities/post'
import { shareOpportunity } from '@/features/opportunity-actions'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { MemoryRouter } from 'react-router-dom'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const origin = 'https://tutornet.example/find-requests?subjects=math'

test('one saved opportunity state is shared and Save exposes Saved/Unsave accessibly', () => {
  initializeOffers([])
  const applicationsBefore = getOffers()
  const id = 'save-state-test'
  if (isOpportunitySaved(id)) toggleOpportunitySaved(id)
  expect(toggleOpportunitySaved(id)).toBe(true)
  const savedMarkup = renderToStaticMarkup(React.createElement(SaveButton, {
    variant: 'engagement', saved: isOpportunitySaved(id), onToggle: () => toggleOpportunitySaved(id),
  }))
  expect(savedMarkup).toContain('aria-label="Unsave"')
  expect(savedMarkup).toContain('aria-pressed="true"')
  expect(savedMarkup).toContain('>Saved</span>')
  expect(toggleOpportunitySaved(id)).toBe(false)
  expect(getOffers()).toBe(applicationsBefore)
})

test('Home Feed and Find Requests cards read the same saved state with one action row save each', () => {
  const post = getFeedPosts().find(item => item.request?.status === 'OPEN')
  if (isOpportunitySaved(post.request.id)) toggleOpportunitySaved(post.request.id)
  toggleOpportunitySaved(post.request.id)
  const renderCard = variant => renderToStaticMarkup(React.createElement(MemoryRouter, null,
    React.createElement(OpportunityCard, { variant, post, applications: [], canApply: true })))
  const homeMarkup = renderCard('feed')
  const requestsMarkup = renderCard('list')
  for (const markup of [homeMarkup, requestsMarkup]) {
    expect(markup).toContain('aria-label="Unsave"')
    expect(markup).toContain('aria-pressed="true"')
    expect(markup.match(/aria-label="Unsave"/g)).toHaveLength(1)
    expect(markup).toContain('aria-label="Share"')
  }
  expect(requestsMarkup.indexOf('aria-label="Unsave"')).toBeGreaterThan(requestsMarkup.indexOf('</section>'))
  toggleOpportunitySaved(post.request.id)
})

test('Share prefers Web Share API and uses the current origin plus detail route', async () => {
  const share = vi.fn().mockResolvedValue(undefined)
  const result = await shareOpportunity('request-42', 'Physics tutor', {
    navigatorRef: { share },
    windowRef: { location: { href: origin } },
    documentRef: {},
  })
  expect(share).toHaveBeenCalledWith({ title: 'Physics tutor', url: 'https://tutornet.example/opportunity/request-42' })
  expect(result).toMatchObject({ status: 'shared', url: 'https://tutornet.example/opportunity/request-42' })
})

test('Share falls back to clipboard when Web Share is unavailable', async () => {
  const writeText = vi.fn().mockResolvedValue(undefined)
  const result = await shareOpportunity('request-7', 'Math tutor', {
    navigatorRef: { clipboard: { writeText } },
    windowRef: { location: { href: origin } },
    documentRef: {},
  })
  expect(writeText).toHaveBeenCalledWith('https://tutornet.example/opportunity/request-7')
  expect(result.status).toBe('copied')
})

test('Share uses document copy fallback and rejects when copying fails', async () => {
  const input = { style: {}, setAttribute: vi.fn(), select: vi.fn() }
  const body = { appendChild: vi.fn(), removeChild: vi.fn() }
  const documentRef = { createElement: vi.fn(() => input), body, execCommand: vi.fn(() => true) }
  const result = await shareOpportunity('request-8', 'English tutor', {
    navigatorRef: {}, windowRef: { location: { href: origin } }, documentRef,
  })
  expect(documentRef.execCommand).toHaveBeenCalledWith('copy')
  expect(input.value).toBe('https://tutornet.example/opportunity/request-8')
  expect(result.status).toBe('copied')
  await expect(shareOpportunity('request-9', 'Tutor', {
    navigatorRef: {}, windowRef: { location: { href: origin } }, documentRef: { createElement: vi.fn() },
  })).rejects.toThrow('Clipboard is unavailable')
})

test('Share does not mutate application mock state', async () => {
  initializeOffers([])
  const before = getOffers()
  await shareOpportunity('request-share-only', 'Tutor', {
    navigatorRef: { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } },
    windowRef: { location: { href: origin } }, documentRef: {},
  })
  expect(getOffers()).toBe(before)
})
