import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import {
  composerReducer, COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE, validateMedia,
  MEDIA_KINDS, MEDIA_RULES, uploadMedia, POST_VISIBILITY, createPost,
} from '@/features/create-post'
import {
  canCreateTutorRequest, validateTutorRequest, INITIAL_REQUEST, createTutorRequest,
  updateTutorRequest, CreateTutorRequestModal,
} from '@/features/create-tutor-request'
import { getCreatedPosts } from '@/entities/post'
import { getOpportunities } from '@/entities/opportunity'
import { getPostsForFeed } from '@/features/feed'
import { getVisibleRequests, filterOpportunities, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { ROLES, OPPORTUNITY_STATUS, FEED_ITEM_TYPES } from '@/shared/constants'

beforeEach(() => { vi.stubGlobal('React', React); vi.useFakeTimers() })
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })

const user = (roles = [ROLES.LEARNER]) => ({ id: crypto.randomUUID(), name: 'Test Learner', initials: 'TL', roles, location: 'Da Nang' })
const validRequest = {
  ...INITIAL_REQUEST, subjectId: 'math', gradeId: '8', area: 'Hai Chau',
  feeAmount: '150000', feeUnit: 'SESSION', days: ['MONDAY'], times: ['Evening'],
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
    [[ROLES.PARENT], false], [[ROLES.LEARNER], true], [[ROLES.TUTOR], false],
    [[ROLES.TUTOR, ROLES.PARENT], false], [[ROLES.LEARNER, ROLES.TUTOR], true],
    [[ROLES.TUTOR, ROLES.LEARNER], true], [[], false],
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
  test('required fields, mode, schedule and budget are validated', () => {
    expect(validateTutorRequest(validRequest)).toEqual({})
    expect(validateTutorRequest(INITIAL_REQUEST)).toMatchObject({ subjectId: expect.any(String), gradeId: expect.any(String), feeAmount: expect.any(String), days: expect.any(String), times: expect.any(String) })
    expect(validateTutorRequest({ ...validRequest, feeAmount: '-1' }).feeAmount).toContain('non-negative')
    expect(validateTutorRequest({ ...validRequest, feeAmount: '200000' })).toEqual({})
    expect(validateTutorRequest({ ...validRequest, feeUnit: 'BAD' }).feeUnit).toBeTruthy()
    expect(validateTutorRequest({ ...validRequest, description: 'x'.repeat(501) }).description).toBeTruthy()
  })
})

test('failed saves do not publish a request or block a subsequent save', async () => {
  const account = user()
  const previous = getOpportunities().length
  await expect(createTutorRequest(account, validRequest, {
    save: async () => { throw new Error('Save failed') },
  })).rejects.toThrow('Save failed')
  expect(getOpportunities()).toHaveLength(previous)
  const request = await createTutorRequest(account, validRequest, { save: async opportunity => opportunity })
  expect(getOpportunities()).toContain(request)
})

test.each(['FREE', 'PLUS', 'PRO', undefined])('does not invent a monthly quota for plan %s', async plan => {
  const account = { ...user(), ...(plan ? { subscription: { plan } } : {}) }
  const requests = await Promise.all(Array.from({ length: 5 }, () => createTutorRequest(account, validRequest, { save: async opportunity => opportunity })))
  expect(new Set(requests.map(request => request.id)).size).toBe(5)
  expect(getOpportunities().filter(request => request.createdBy === account.id)).toHaveLength(5)
})

test('created requests remain OPEN and visible in Home and Find Requests', async () => {
  const account = user()
  const pending = createTutorRequest(account, validRequest, { save: async opportunity => opportunity })
  await vi.runAllTimersAsync()
  const request = await pending
  expect(request.status).toBe(OPPORTUNITY_STATUS.OPEN)
  expect(request).not.toHaveProperty('engagement')
  expect(request).not.toHaveProperty('comments')
  expect(getOpportunities()).toContain(request)
  expect(getPostsForFeed().some(post => post.request?.id === request.id)).toBe(true)
  const list = filterOpportunities(getVisibleRequests(getPostsForFeed().filter(post => post.request), [], INITIAL_OPPORTUNITY_FILTERS), INITIAL_OPPORTUNITY_FILTERS)
  expect(list.some(post => post.request.id === request.id)).toBe(true)
})

test.each(['', '   ', 'Hà Nội, Cầu Giấy', 'Hồ Chí Minh, Quận 1'])('accepts optional unrestricted location %j on create and edit', async area => {
  const account = user()
  const values = { ...validRequest, area }
  const save = async opportunity => opportunity
  expect(validateTutorRequest(values)).toEqual({})
  const request = await createTutorRequest(account, values, { save })
  expect(request.location).toBe(area.trim())
  const edited = await updateTutorRequest(account, request, { ...values, area: 'Huế' }, { save })
  expect(edited.location).toBe('Huế')
})

test('request modal offers an optional location field without a Da Nang restriction', () => {
  const markup = renderToStaticMarkup(React.createElement(CreateTutorRequestModal, { user: user(), onClose: vi.fn(), onSuccess: vi.fn() }))
  expect(markup).toContain('Location (optional)')
  expect(markup).not.toContain('Da Nang district')
  const input = markup.match(/<input\b[^>]*id="request-area"[^>]*>/)?.[0]
  expect(input).toBeTruthy()
  expect(input).not.toMatch(/\brequired(?:=|\s|>)/)
  expect(input).not.toContain('list=')
})

test('dual-role learners can create and edit without changing assigned roles', async () => {
  const roles = Object.freeze([ROLES.TUTOR, ROLES.LEARNER])
  const account = Object.freeze(user(roles))
  const save = async opportunity => opportunity
  const request = await createTutorRequest(account, validRequest, { save })
  expect(request.createdBy).toBe(account.id)
  expect(request.poster.subtitle).toMatch(/^learner ·/)
  const edited = await updateTutorRequest(account, request, { ...validRequest, area: 'Hà Nội' }, { save })
  expect(edited.createdBy).toBe(account.id)
  expect(account.roles).toBe(roles)
  expect(account.roles).toEqual([ROLES.TUTOR, ROLES.LEARNER])
})

test.each([[ROLES.PARENT], [ROLES.TUTOR], [ROLES.PARENT, ROLES.TUTOR], []])('denies create and edit without Learner role: %s', async (...roles) => {
  const account = user(roles)
  const save = vi.fn()
  await expect(createTutorRequest(account, validRequest, { save })).rejects.toThrow('Only learners')
  await expect(updateTutorRequest(account, { id: 'owned', createdBy: account.id, status: OPPORTUNITY_STATUS.OPEN }, validRequest, { save })).rejects.toThrow('Only learners')
  expect(save).not.toHaveBeenCalled()
})

test('posts publish text/attachments/visibility at the top of the feed', async () => {
  const account = user([ROLES.TUTOR])
  vi.setSystemTime(Math.max(Date.now(), ...getOpportunities().map(item => item.createdAt ?? 0)) + 1000)
  const publish = async ({ user: author, content, attachments, visibility }) => {
    const created = { id: crypto.randomUUID(), type: FEED_ITEM_TYPES.SOCIAL_POST, author, content, attachments, visibility, createdAt: Date.now(), engagement: { likes: 0, comments: 0 } }
    getCreatedPosts().unshift(created)
    return created
  }
  const pending = createPost(account, { content: 'Exam prep tips', visibility: POST_VISIBILITY.CONNECTIONS, attachments: [image({ url: 'blob:published' })] }, { publish })
  await vi.runAllTimersAsync()
  const created = await pending
  expect(created.type).toBe(FEED_ITEM_TYPES.SOCIAL_POST)
  expect(created.visibility).toBe(POST_VISIBILITY.CONNECTIONS)
  expect(created.attachments).toHaveLength(1)
  expect(getCreatedPosts()[0]).toBe(created)
  expect(getPostsForFeed()[0]).toBe(created)
  await expect(createPost(account, { content: '' }, { publish })).rejects.toThrow()
  await expect(createPost(account, { content: 'x'.repeat(1001) }, { publish })).rejects.toThrow()
})
