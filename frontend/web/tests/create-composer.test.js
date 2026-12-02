import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { Buffer } from 'node:buffer'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import {
  composerReducer, COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE, validateMedia,
  MEDIA_KINDS, MEDIA_RULES,
} from '@/features/create-post'
import {
  canCreateTutorRequest, validateTutorRequest, INITIAL_REQUEST, CreateTutorRequestModal,
} from '@/features/create-tutor-request'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { ROLES } from '@/shared/constants'

beforeEach(() => { vi.stubGlobal('React', React); vi.useFakeTimers() })
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })

const user = (roles = [ROLES.LEARNER]) => ({ id: crypto.randomUUID(), name: 'Test Learner', initials: 'TL', roles, location: 'Da Nang' })
const validRequest = {
  ...INITIAL_REQUEST, subjectId: 'math', gradeId: '8', area: 'Hai Chau',
  budgetMin: '150000', budgetMax: '200000', days: ['MONDAY'], times: ['Evening'],
}
const image = (changes = {}) => ({ name: 'photo.jpg', type: 'image/jpeg', size: 1000, ...changes })

describe('composer state', () => {
  test('focus expands; empty cancel collapses', () => {
    const expanded = composerReducer(INITIAL_COMPOSER_STATE, { type: COMPOSER_ACTIONS.EXPAND })
    expect(expanded.expanded).toBe(true)
    expect(composerReducer(expanded, { type: COMPOSER_ACTIONS.CANCEL })).toEqual(INITIAL_COMPOSER_STATE)
  })
  test.each([['Draft', false], ['', true]])('text or attachments require unsaved confirmation', (content, hasAttachments) => {
    const state = { expanded: true, content, confirmDiscard: false }
    const confirm = composerReducer(state, { type: COMPOSER_ACTIONS.CANCEL, hasAttachments })
    expect(confirm.confirmDiscard).toBe(true)
    expect(composerReducer(confirm, { type: COMPOSER_ACTIONS.KEEP })).toEqual(state)
    expect(composerReducer(confirm, { type: COMPOSER_ACTIONS.DISCARD })).toEqual(INITIAL_COMPOSER_STATE)
  })
})

describe('file validation', () => {
  test.each(['image/jpeg', 'image/png', 'image/webp'])('accepts %s up to the image size boundary', type => {
    expect(validateMedia([image({ type, size: MEDIA_RULES.photo.maxSize })], MEDIA_KINDS.PHOTO)[0].error).toBe('')
  })
  // Social Content contract: one JPEG/PNG/WebP image per post, at most 10 MB.
  test('rejects unsupported image types and images over 10 MB', () => {
    expect(validateMedia([image({ type: 'image/gif' })], MEDIA_KINDS.PHOTO)[0].error).toContain('JPEG')
    expect(validateMedia([image({ size: 10 * 1024 * 1024 })], MEDIA_KINDS.PHOTO)[0].error).toBe('')
    expect(validateMedia([image({ size: MEDIA_RULES.photo.maxSize + 1 })], MEDIA_KINDS.PHOTO)[0].error).toContain('10 MB')
  })
  test('limits a post to one image across previous and new selections', () => {
    const results = validateMedia([image(), image()], MEDIA_KINDS.PHOTO)
    expect(results[0].error).toBe('')
    expect(results[1].error).toContain('1 files')
    expect(validateMedia([image()], MEDIA_KINDS.PHOTO, 1)[0].error).toContain('1 files')
  })
  test('PDF validation enforces type, 10 MB size and three-file count', () => {
    const pdf = image({ name: 'notes.pdf', type: 'application/pdf', size: MEDIA_RULES.document.maxSize })
    expect(validateMedia([pdf], MEDIA_KINDS.DOCUMENT)[0].error).toBe('')
    expect(validateMedia([image()], MEDIA_KINDS.DOCUMENT)[0].error).toContain('PDF')
    expect(validateMedia([{ ...pdf, size: pdf.size + 1 }], MEDIA_KINDS.DOCUMENT)[0].error).toContain('10 MB')
    expect(validateMedia([pdf], MEDIA_KINDS.DOCUMENT, 3)[0].error).toContain('3 files')
  })
})

describe('request roles and validation', () => {
  test.each([
    [[ROLES.PARENT], false], [[ROLES.LEARNER], true], [[ROLES.TUTOR], false],
    [[ROLES.TUTOR, ROLES.PARENT], false], [[ROLES.LEARNER, ROLES.TUTOR], true],
    [[ROLES.TUTOR, ROLES.LEARNER], true], [[], false],
  ])('Create request visibility follows roles %s', (roles, visible) => {
    const account = user(roles)
    expect(canCreateTutorRequest(account)).toBe(visible)
    const markup = renderToStaticMarkup(React.createElement(QueryClientProvider, { client: new QueryClient() }, React.createElement(Composer, { user: account })))
    expect(markup.includes('aria-label="Create request"')).toBe(visible)
    expect(markup).toContain('aria-label="Photo"')
    // Documents are not part of the Social Content contract: shown disabled with the reason.
    expect(markup).toMatch(/<button[^>]*disabled=""[^>]*aria-label="Document \(PDF attachments aren’t available yet\)"/)
    expect(markup).toContain('h-10 w-10')
    expect(markup).toContain('aria-label="Choose PDF documents"')
  })
  test('required fields, mode, schedule and budget are validated', () => {
    expect(validateTutorRequest(validRequest)).toEqual({})
    expect(validateTutorRequest(INITIAL_REQUEST)).toMatchObject({ subjectId: expect.any(String), gradeId: expect.any(String), budget: expect.any(String), days: expect.any(String), times: expect.any(String) })
    expect(validateTutorRequest({ ...validRequest, budgetMin: '210000' }).budget).toContain('less than or equal')
    expect(validateTutorRequest({ ...validRequest, budgetMin: '200000' })).toEqual({})
    expect(validateTutorRequest({ ...validRequest, budgetMax: 'NaN' }).budget).toBeTruthy()
    expect(validateTutorRequest({ ...validRequest, description: 'x'.repeat(501) }).description).toBeTruthy()
  })
})

// Create posts to Marketplace (Phase 2B): location is split into the contract's optional
// province/district (shown for Offline/Hybrid) and online platform (shown for Online/Hybrid).
test('create modal offers optional, unrestricted location fields from the Marketplace contract', () => {
  const client = new QueryClient()
  // The form is offered only to a session whose Identity token has the Learner role.
  const payload = Buffer.from(JSON.stringify({ sub: 'u1', roles: ['LEARNER'] })).toString('base64url')
  const storage = new Map([['access_token', `e30.${payload}.sig`]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
  const markup = renderToStaticMarkup(React.createElement(QueryClientProvider, { client }, React.createElement(CreateTutorRequestModal, { user: user(), onClose: vi.fn(), onSuccess: vi.fn() })))
  expect(markup).not.toContain('Da Nang district')
  const platform = markup.match(/<input\b[^>]*id="request-platform"[^>]*>/)?.[0]
  expect(platform).toBeTruthy()
  expect(platform).not.toMatch(/\brequired(?:=|\s|>)/)
  expect(platform).not.toContain('list=')
  expect(markup).toContain('id="request-title"')
  expect(markup).not.toContain('id="request-area"')
  // Tuition fee: one optional amount (Marketplace feeAmount) with its unit and the negotiable flag;
  // the former disabled min–max budget range is gone.
  const fee = markup.match(/<input\b[^>]*id="request-fee"[^>]*>/)?.[0]
  expect(fee).toBeTruthy()
  expect(fee).not.toMatch(/\b(required|disabled)(?:=|\s|>)/)
  expect(markup).toContain('id="request-fee-unit"')
  expect(markup).toContain('The fee is negotiable')
  expect(markup).not.toContain('Budget can’t be added yet')
  client.clear()
})

test('create modal explains the role requirement instead of a form for non-Learner sessions', () => {
  const client = new QueryClient()
  for (const roles of [['TUTOR'], []]) {
    const payload = Buffer.from(JSON.stringify({ sub: 'u2', roles })).toString('base64url')
    vi.stubGlobal('localStorage', { getItem: key => (key === 'access_token' ? `e30.${payload}.sig` : null), setItem() {}, removeItem() {} })
    const markup = renderToStaticMarkup(React.createElement(QueryClientProvider, { client }, React.createElement(CreateTutorRequestModal, { user: user(), onClose: vi.fn(), onSuccess: vi.fn() })))
    expect(markup).toContain('Only accounts with the Learner role can post tutoring requests.')
    expect(markup).not.toContain('id="request-title"')
  }
  client.clear()
})
