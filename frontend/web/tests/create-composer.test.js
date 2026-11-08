import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import {
  composerReducer, COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE, validateMedia,
  MEDIA_KINDS, MEDIA_RULES, uploadMedia, POST_VISIBILITY, createPost,
} from '@/features/create-post'
import {
  canCreateTutorRequest, validateTutorRequest, INITIAL_REQUEST, createTutorRequest,
  checkOpportunityQuota, FREE_MONTHLY_REQUEST_LIMIT, QUOTA_EXCEEDED,
} from '@/features/create-tutor-request'
import { getCreatedPosts } from '@/entities/post'
import { getOpportunities } from '@/entities/opportunity'
import { getPostsForFeed } from '@/features/feed'
import { getVisibleRequests, filterOpportunities, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { ROLES, OPPORTUNITY_STATUS, FEED_ITEM_TYPES } from '@/shared/constants'

beforeEach(() => { vi.stubGlobal('React', React); vi.useFakeTimers() })
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })

const user = (roles = [ROLES.PARENT]) => ({ id: crypto.randomUUID(), name: 'Test Parent', initials: 'TP', roles, location: 'Da Nang' })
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

describe('file validation and mock upload', () => {
  test.each(['image/jpeg', 'image/png', 'image/webp'])('accepts %s up to the image size boundary', type => {
    expect(validateMedia([image({ type, size: MEDIA_RULES.photo.maxSize })], MEDIA_KINDS.PHOTO)[0].error).toBe('')
  })
  test('rejects unsupported image types and images over 5 MB', () => {
    expect(validateMedia([image({ type: 'image/gif' })], MEDIA_KINDS.PHOTO)[0].error).toContain('JPEG')
    expect(validateMedia([image({ size: MEDIA_RULES.photo.maxSize + 1 })], MEDIA_KINDS.PHOTO)[0].error).toContain('5 MB')
  })
  test('limits image count across previous and new selections', () => {
    const results = validateMedia([image(), image()], MEDIA_KINDS.PHOTO, 4)
    expect(results[0].error).toBe('')
    expect(results[1].error).toContain('5 files')
  })
  test('PDF validation enforces type, 10 MB size and three-file count', () => {
    const pdf = image({ name: 'notes.pdf', type: 'application/pdf', size: MEDIA_RULES.document.maxSize })
    expect(validateMedia([pdf], MEDIA_KINDS.DOCUMENT)[0].error).toBe('')
    expect(validateMedia([image()], MEDIA_KINDS.DOCUMENT)[0].error).toContain('PDF')
    expect(validateMedia([{ ...pdf, size: pdf.size + 1 }], MEDIA_KINDS.DOCUMENT)[0].error).toContain('10 MB')
    expect(validateMedia([pdf], MEDIA_KINDS.DOCUMENT, 3)[0].error).toContain('3 files')
  })
  test('mock upload reports progress and supports cancellation', async () => {
    const progress = vi.fn()
    const upload = uploadMedia(image(), { url: 'blob:photo', onProgress: progress })
    await vi.runAllTimersAsync()
    expect(await upload).toMatchObject({ url: 'blob:photo', name: 'photo.jpg' })
    expect(progress.mock.calls.map(([value]) => value)).toEqual([20, 60, 100])
    const controller = new AbortController()
    const cancelled = uploadMedia(image(), { signal: controller.signal })
    const assertion = expect(cancelled).rejects.toThrow()
    controller.abort()
    await vi.runAllTimersAsync()
    await assertion
  })
})

describe('request roles and validation', () => {
  test.each([
    [[ROLES.PARENT], true], [[ROLES.LEARNER], true], [[ROLES.TUTOR], false],
    [[ROLES.TUTOR, ROLES.PARENT], false], [[], false],
  ])('Create request visibility follows roles %s', (roles, visible) => {
    const account = user(roles)
    expect(canCreateTutorRequest(account)).toBe(visible)
    const markup = renderToStaticMarkup(React.createElement(Composer, { user: account }))
    expect(markup.includes('aria-label="Create request"')).toBe(visible)
    expect(markup).toContain('aria-label="Photo"')
    expect(markup).toContain('aria-label="Document"')
    expect(markup).toContain('h-10 w-10')
    expect(markup).toContain('aria-label="Choose PDF documents"')
  })
  test('required fields, mode, district, schedule and budget are validated', () => {
    expect(validateTutorRequest(validRequest)).toEqual({})
    expect(validateTutorRequest(INITIAL_REQUEST)).toMatchObject({ subjectId: expect.any(String), gradeId: expect.any(String), budget: expect.any(String), area: expect.any(String), days: expect.any(String), times: expect.any(String) })
    expect(validateTutorRequest({ ...validRequest, budgetMin: '210000' }).budget).toContain('less than or equal')
    expect(validateTutorRequest({ ...validRequest, budgetMin: '200000' })).toEqual({})
    expect(validateTutorRequest({ ...validRequest, budgetMax: 'NaN' }).budget).toBeTruthy()
    expect(validateTutorRequest({ ...validRequest, description: 'x'.repeat(501) }).description).toBeTruthy()
  })
})

test('reservations block concurrent excess and release on cancellation/failure', async () => {
  const account = user()
  const reservations = await Promise.all(Array.from({ length: FREE_MONTHLY_REQUEST_LIMIT }, () => checkOpportunityQuota(account)))
  await expect(checkOpportunityQuota(account)).rejects.toMatchObject({ code: QUOTA_EXCEEDED })
  reservations[0].release()
  const replacement = await checkOpportunityQuota(account)
  expect(replacement.status).toBe('reserved')
  replacement.release()
  reservations.forEach(reservation => reservation.release())
  const reservation = await checkOpportunityQuota(account)
  await expect(createTutorRequest(account, validRequest, {
    checkQuota: async () => reservation, save: async () => { throw new Error('Mock failure') },
  })).rejects.toThrow('Mock failure')
  expect(reservation.status).toBe('released')
})

test('success commits quota, creates OPEN requests in Home and Find Requests, and blocks monthly overflow', async () => {
  const account = user()
  for (let index = 0; index < FREE_MONTHLY_REQUEST_LIMIT; index++) {
    const reservation = await checkOpportunityQuota(account)
    const pending = createTutorRequest(account, validRequest, { checkQuota: async () => reservation })
    await vi.runAllTimersAsync()
    const request = await pending
    expect(reservation.status).toBe('committed')
    expect(request.status).toBe(OPPORTUNITY_STATUS.OPEN)
    expect(request).not.toHaveProperty('engagement')
    expect(request).not.toHaveProperty('comments')
    expect(getOpportunities()).toContain(request)
    expect(getPostsForFeed()[0].request.id).toBe(request.id)
    const list = filterOpportunities(getVisibleRequests(getPostsForFeed().filter(post => post.request), [], INITIAL_OPPORTUNITY_FILTERS), INITIAL_OPPORTUNITY_FILTERS)
    expect(list.some(post => post.request.id === request.id)).toBe(true)
  }
  await expect(createTutorRequest(account, validRequest)).rejects.toMatchObject({ code: QUOTA_EXCEEDED })
  const nextMonth = new Date()
  nextMonth.setMonth(nextMonth.getMonth() + 1)
  const next = await checkOpportunityQuota(account, { now: nextMonth })
  expect(next.status).toBe('reserved')
  next.release()
})

test('posts publish text/attachments/visibility at the top of the feed', async () => {
  const account = user([ROLES.TUTOR])
  vi.setSystemTime(Math.max(Date.now(), ...getOpportunities().map(item => item.createdAt ?? 0)) + 1000)
  const pending = createPost(account, { content: 'Exam prep tips', visibility: POST_VISIBILITY.CONNECTIONS, attachments: [image({ url: 'blob:published' })] })
  await vi.runAllTimersAsync()
  const created = await pending
  expect(created.type).toBe(FEED_ITEM_TYPES.SOCIAL_POST)
  expect(created.visibility).toBe(POST_VISIBILITY.CONNECTIONS)
  expect(created.attachments).toHaveLength(1)
  expect(getCreatedPosts()[0]).toBe(created)
  expect(getPostsForFeed()[0]).toBe(created)
  await expect(createPost(account, { content: '' })).rejects.toThrow()
  await expect(createPost(account, { content: 'x'.repeat(1001) })).rejects.toThrow()
})
