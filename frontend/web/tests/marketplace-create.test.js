import { describe, expect, it, test } from 'vitest'
import { AxiosError } from 'axios'
import { QueryClient, MutationObserver } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { TEACHING_MODES } from '@/shared/constants'
import {
  toCreateOpportunityRequest, normalizeOpportunity, toContractTeachingMode, fromContractTeachingMode,
  mapOpportunityFieldErrors, getCreateOpportunityErrorMessage, marketplaceKeys,
} from '@/entities/opportunity'
import { toCatalogOptions } from '@/entities/skill'
import { validateOpportunityForm, OPPORTUNITY_FORM_INITIAL, opportunityFormWindows } from '@/features/create-tutor-request'

const SUBJECT = { id: '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e5f', name: 'Math' }
const GRADE = { id: '6b2f1a3d-4e5c-4d7b-9f0a-1b2c3d4e5f60', name: 'Grade 8' }
const catalog = { subjects: [SUBJECT], grades: [GRADE] }
const valid = (changes = {}) => ({
  ...OPPORTUNITY_FORM_INITIAL, subjectId: SUBJECT.id, gradeId: GRADE.id, title: 'Toán lớp 8', description: 'Ôn thi học kỳ',
  schedule: { MONDAY: '18:00' }, ...changes,
})
const errorsOf = changes => validateOpportunityForm(valid(changes), catalog)

describe('Create Tutor Request validation (EP / BVA)', () => {
  it('accepts a complete request', () => expect(errorsOf()).toEqual({}))

  it('requires every mandatory field when empty', () => {
    expect(validateOpportunityForm(OPPORTUNITY_FORM_INITIAL, catalog)).toMatchObject({
      subjectId: expect.any(String), gradeId: expect.any(String), title: expect.any(String),
      description: expect.any(String), schedule: expect.any(String),
    })
  })

  it.each([
    ['title', '', 'Enter a title.'], ['title', '   \t ', 'Enter a title.'], ['title', 'a'.repeat(256), 'Title must be 255 characters or fewer.'],
    ['description', '', 'Describe what you need help with.'], ['description', '  \n ', 'Describe what you need help with.'],
    ['description', 'x'.repeat(501), 'Description must be 500 characters or fewer.'],
  ])('%s %j is invalid', (field, value, message) => {
    expect(errorsOf({ [field]: value })[field]).toBe(message)
  })

  it.each([
    ['title', 'a'], ['title', 'a'.repeat(255)], ['title', `  ${'a'.repeat(255)}  `], ['description', 'x'.repeat(500)],
    ['title', 'Gia sư Tiếng Việt — lớp 8 (cô Hằng)'], ['title', '数学 tutor 🧮'],
  ])('%s %j is valid (boundary, Unicode, trimmed before counting)', (field, value) => {
    expect(errorsOf({ [field]: value })[field]).toBeUndefined()
  })

  it('counts UTF-16 units like the server (an emoji counts as 2)', () => {
    expect(errorsOf({ title: `${'a'.repeat(253)}🧮` }).title).toBeUndefined()
    expect(errorsOf({ title: `${'a'.repeat(254)}🧮` }).title).toBeDefined()
  })

  it.each([['', 'Choose a subject.'], ['math', 'Choose a subject from the list.'], ['11111111-1111-4111-8111-111111111111', 'Choose a subject from the list.']])(
    'subjectId %j must come from the Skill catalog', (subjectId, message) => {
      expect(errorsOf({ subjectId }).subjectId).toBe(message)
    })

  it('rejects a grade id that is not in the catalog', () => {
    expect(errorsOf({ gradeId: '8' }).gradeId).toBe('Choose a grade from the list.')
  })

  it('rejects an unknown teaching mode', () => {
    expect(errorsOf({ teachingMode: 'BOTH' }).teachingMode).toBe('Choose a teaching mode.')
  })

  // Decision table: which optional fields are shown, checked and sent for each mode.
  it.each([
    [TEACHING_MODES.ONLINE, { province: false, district: false, onlinePlatform: true }],
    [TEACHING_MODES.OFFLINE, { province: true, district: true, onlinePlatform: false }],
    [TEACHING_MODES.HYBRID, { province: true, district: true, onlinePlatform: true }],
  ])('mode %s checks only its own optional fields', (teachingMode, checked) => {
    const errors = errorsOf({ teachingMode, province: 'p'.repeat(101), district: 'd'.repeat(101), onlinePlatform: 'o'.repeat(256) })
    for (const [field, isChecked] of Object.entries(checked)) expect(Boolean(errors[field])).toBe(isChecked)
  })

  it.each([['province', 100], ['district', 100], ['onlinePlatform', 255]])('%s accepts %i characters and is optional', (field, max) => {
    const teachingMode = TEACHING_MODES.HYBRID
    expect(errorsOf({ teachingMode, [field]: 'x'.repeat(max) })[field]).toBeUndefined()
    expect(errorsOf({ teachingMode, [field]: '' })[field]).toBeUndefined()
    expect(errorsOf({ teachingMode, [field]: 'x'.repeat(max + 1) })[field]).toBeDefined()
  })

  // Phase 2C.1 decision: the budget range cannot be saved (BE-024), so it is neither collected,
  // validated nor sent.
  it('does not collect or validate a budget', () => {
    expect(OPPORTUNITY_FORM_INITIAL).not.toHaveProperty('budgetMin')
    expect(OPPORTUNITY_FORM_INITIAL).not.toHaveProperty('budgetMax')
    expect(errorsOf({ budgetMin: '', budgetMax: '' })).toEqual({})
    expect(errorsOf({ budgetMin: '300', budgetMax: '200' })).toEqual({})
    expect(toCreateOpportunityRequest(valid({ budgetMin: '1', budgetMax: '2' }))).not.toHaveProperty('feeAmount')
  })

  it('needs at least one day with a valid start time (FIX-25)', () => {
    expect(errorsOf({ schedule: {} }).schedule).toBeDefined()
    expect(errorsOf({ schedule: { MONDAY: '22:30' } }).schedule).toMatch(/Mon/) // 22:30 + 90 min crosses midnight
    expect(errorsOf({ schedule: { MONDAY: '18:10' } }).schedule).toBeDefined() // not on the quarter hour
    expect(errorsOf({ schedule: { MONDAY: '22:30' }, sessionDuration: 60 })).toEqual({})
    expect(errorsOf({ sessionDuration: 45 }).schedule).toBeDefined()
  })
})

describe('Marketplace contract mapping', () => {
  it('maps the UI teaching modes to the contract and back', () => {
    expect([TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE, TEACHING_MODES.HYBRID].map(toContractTeachingMode)).toEqual(['ONLINE', 'OFFLINE', 'BOTH'])
    expect(['ONLINE', 'OFFLINE', 'BOTH', 'HYBRID'].map(fromContractTeachingMode)).toEqual([TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE, TEACHING_MODES.HYBRID, null])
  })

  it('posts only contract fields, trimmed, with one window per day (start + session length)', () => {
    const values = valid({
      title: '  Toán  ', description: ' Ôn thi ', teachingMode: TEACHING_MODES.HYBRID, province: ' Hà Nội ', district: '   ',
      onlinePlatform: 'Zoom', schedule: { SATURDAY: '09:00', MONDAY: '18:15' }, sessionDuration: 90,
    })
    const body = toCreateOpportunityRequest(values, { timePreferences: opportunityFormWindows(values) })
    expect(body).toEqual({
      subjectId: SUBJECT.id, gradeId: GRADE.id, title: 'Toán', description: 'Ôn thi', teachingMode: 'BOTH',
      province: 'Hà Nội', onlinePlatform: 'Zoom',
      timePreferences: [
        { dayOfWeek: 'MONDAY', startTime: '18:15:00', endTime: '19:45:00' }, { dayOfWeek: 'SATURDAY', startTime: '09:00:00', endTime: '10:30:00' },
      ],
    })
    expect(body).not.toHaveProperty('feeAmount')
    expect(body).not.toHaveProperty('budgetMin')
  })

  it('omits location for Online and the platform for Offline', () => {
    const online = toCreateOpportunityRequest(valid({ teachingMode: TEACHING_MODES.ONLINE, province: 'Huế', onlinePlatform: 'Meet' }))
    const offline = toCreateOpportunityRequest(valid({ teachingMode: TEACHING_MODES.OFFLINE, province: 'Huế', onlinePlatform: 'Meet' }))
    expect(online).toMatchObject({ teachingMode: 'ONLINE', onlinePlatform: 'Meet' })
    expect(online).not.toHaveProperty('province')
    expect(offline).toMatchObject({ teachingMode: 'OFFLINE', province: 'Huế' })
    expect(offline).not.toHaveProperty('onlinePlatform')
  })

  it('normalizes a response and never guesses unknown enums', () => {
    const dto = { id: 'o1', learnerUserId: 'u1', subjectId: 's', gradeId: 'g', title: 't', description: 'd', teachingMode: 'BOTH', status: 'CANCELLED', feeAmount: 200000.5, feeUnit: 'SESSION', feeNegotiable: true, timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '20:00:00' }] }
    expect(normalizeOpportunity(dto)).toMatchObject({ teachingMode: TEACHING_MODES.HYBRID, status: 'CANCELLED', fee: { amount: 200000.5, unit: 'SESSION', negotiable: true }, timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }] })
    expect(normalizeOpportunity({ ...dto, teachingMode: 'HYBRID', status: 'MATCHED', feeAmount: null })).toMatchObject({ teachingMode: null, status: null, fee: null })
  })
})

describe('Skill catalog options', () => {
  it('keeps only active entries with a canonical UUID and a name, without duplicates', () => {
    const options = toCatalogOptions([
      { id: SUBJECT.id, name: ' Math ', status: 'ACTIVE' }, { id: SUBJECT.id, name: 'Math again', status: 'ACTIVE' },
      { id: 'math', name: 'Legacy', status: 'ACTIVE' }, { id: GRADE.id, name: 'Old', status: 'INACTIVE' },
      { id: '7c3a2b4e-5f6d-4e8c-8a1b-2c3d4e5f6071', name: '  ', status: 'ACTIVE' }, null,
    ])
    expect(options).toEqual([{ id: SUBJECT.id, code: undefined, name: 'Math', sortOrder: null }])
    expect(toCatalogOptions(null)).toEqual([])
  })

  it('orders grades by sortOrder', () => {
    const grades = toCatalogOptions([
      { id: '00000000-0000-4000-8000-000000000010', name: 'Grade 10', sortOrder: 10, status: 'ACTIVE' },
      { id: '00000000-0000-4000-8000-000000000002', name: 'Grade 2', sortOrder: 2, status: 'ACTIVE' },
    ], { sortBy: 'sortOrder' })
    expect(grades.map(item => item.name)).toEqual(['Grade 2', 'Grade 10'])
  })
})

const httpError = (status, data) => new AxiosError('x', 'ERR_BAD_RESPONSE', {}, null, { status, data, headers: {}, config: {}, statusText: '' })
describe('Marketplace errors', () => {
  it('maps server field errors to form fields', () => {
    const error = httpError(422, { code: 'VALIDATION_FAILED', fieldErrors: [
      { field: 'skill', message: 'Subject and grade must both be active Skill resources' },
      { field: 'title', message: 'title must be at most 255 characters' },
      { field: 'timePreferences', message: 'startTime must be before endTime' },
      { field: 'feeAmount', message: 'x' },
    ] })
    const { formErrors, unmapped } = mapOpportunityFieldErrors(error)
    expect(formErrors).toEqual({
      subjectId: 'This subject or grade is no longer available. Choose another one.',
      gradeId: 'This subject or grade is no longer available. Choose another one.',
      title: 'Title must be at most 255 characters.',
      schedule: 'Choose a valid weekly schedule.',
    })
    expect(unmapped).toEqual(['feeAmount'])
    expect(getCreateOpportunityErrorMessage(error)).toBe('Please check: feeAmount. Your request was not posted.')
  })

  test.each([
    [httpError(400, { code: 'MALFORMED_JSON' }), /format/],
    [httpError(401, { code: 'UNAUTHORIZED' }), /session has ended/],
    [httpError(403, { code: 'FORBIDDEN' }), /Learner role/],
    [httpError(404, { code: 'RESOURCE_NOT_FOUND' }), /no longer exists/],
    [httpError(409, { code: 'CONFLICT' }), /conflicts/],
    [httpError(422, { code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'title', message: 'x' }] }), /highlighted fields/],
    [httpError(503, { code: 'DEPENDENCY_UNAVAILABLE' }), /temporarily unavailable/],
    [httpError(500, {}), /Something went wrong/],
    [new AxiosError('Network Error', 'ERR_NETWORK'), /Unable to reach/],
  ])('%# gives a message for each failure class', (error, message) => {
    expect(getCreateOpportunityErrorMessage(error)).toMatch(message)
  })
})

describe('create mutation', () => {
  it('posts once, is not retried and has no mock fallback', async () => {
    const calls = []
    const adapter = api.defaults.adapter
    api.defaults.adapter = async config => {
      calls.push(`${config.method} ${config.url}`)
      throw httpError(500, {})
    }
    try {
      const { useCreateOpportunity } = await import('@/entities/opportunity/model/marketplaceQueries')
      expect(useCreateOpportunity).toBeTypeOf('function')
      const client = new QueryClient()
      const marketplaceApi = await import('@/entities/opportunity/api/marketplaceApi')
      const observer = new MutationObserver(client, { mutationFn: body => marketplaceApi.createOpportunity(body), retry: false })
      await expect(observer.mutate({ title: 't' })).rejects.toBeInstanceOf(AxiosError)
      expect(calls).toEqual(['post /api/v1/opportunities'])
    } finally {
      api.defaults.adapter = adapter
    }
  })

  it('scopes cache keys by user', () => {
    expect(marketplaceKeys.mine('u1')).toEqual(['marketplace', 'u1', 'opportunities', 'mine'])
    expect(marketplaceKeys.opportunity('u1', 'o1')).toEqual(['marketplace', 'u1', 'opportunities', 'o1'])
  })
})

describe('tuition fee (one Marketplace fee: feeAmount + feeUnit + feeNegotiable)', () => {
  const body = changes => toCreateOpportunityRequest(valid(changes))
  it('sends no fee when the amount is blank', () => {
    const request = body({ feeAmount: '', feeUnit: 'SESSION' })
    expect(request).not.toHaveProperty('feeAmount')
    expect(request).not.toHaveProperty('feeUnit')
    expect(request).not.toHaveProperty('feeNegotiable')
  })
  it('sends the amount as a number with its unit, and the negotiable flag when set', () => {
    expect(body({ feeAmount: '200000', feeUnit: 'HOUR', feeNegotiable: true })).toMatchObject({ feeAmount: 200000, feeUnit: 'HOUR', feeNegotiable: true })
    expect(body({ feeAmount: '1,500,000.50', feeUnit: 'MONTH' })).toMatchObject({ feeAmount: 1500000.5, feeUnit: 'MONTH' })
    expect(body({ feeNegotiable: true })).toMatchObject({ feeNegotiable: true })
  })
  it.each([['-1'], ['abc'], ['12345678901'], ['1.234']])('rejects the amount %s (BE: ≥ 0, 10 digits, 2 decimals)', amount => {
    expect(validateOpportunityForm(valid({ feeAmount: amount }), catalog).feeAmount).toBeTruthy()
  })
  it.each([['0'], ['200000'], ['9999999999.99']])('accepts the amount %s', amount => {
    expect(validateOpportunityForm(valid({ feeAmount: amount, feeUnit: 'SESSION' }), catalog).feeAmount).toBeUndefined()
  })
  it('requires a known unit with an amount', () => {
    expect(validateOpportunityForm(valid({ feeAmount: '100', feeUnit: 'WEEK' }), catalog).feeUnit).toBeTruthy()
  })
})

test('an OFFLINE request needs a province (feat/marketplace-service); ONLINE and HYBRID do not', () => {
  expect(validateOpportunityForm(valid({ teachingMode: TEACHING_MODES.OFFLINE, province: '  ' }), catalog).province).toMatch(/province or city/i)
  expect(validateOpportunityForm(valid({ teachingMode: TEACHING_MODES.OFFLINE, province: 'Hà Nội' }), catalog).province).toBeUndefined()
  expect(validateOpportunityForm(valid({ teachingMode: TEACHING_MODES.HYBRID, province: '' }), catalog).province).toBeUndefined()
  expect(validateOpportunityForm(valid({ teachingMode: TEACHING_MODES.ONLINE, province: '' }), catalog).province).toBeUndefined()
})

// ---- feat/marketplace-service contract: relationship opportunityId, page headers on the open list
import { vi } from 'vitest'
import { marketplaceApi, normalizeRelationship } from '@/entities/opportunity'

test('a relationship carries its opportunityId when the server sends it, null otherwise', () => {
  expect(normalizeRelationship({ id: 'r1', acceptedOfferId: 'o1', opportunityId: 'q1' }).opportunityId).toBe('q1')
  expect(normalizeRelationship({ id: 'r2', acceptedOfferId: 'o2' }).opportunityId).toBeNull()
})

test('the open list reads X-Has-Next / X-Total-Count, and says "unknown" without them', async () => {
  const get = vi.spyOn(api, 'get')
  get.mockResolvedValueOnce({ data: [], headers: { 'x-has-next': 'false', 'x-total-count': '20' } })
  expect(await marketplaceApi.listOpenOpportunities()).toEqual({ items: [], hasNext: false, total: 20 })
  get.mockResolvedValueOnce({ data: [], headers: {} })
  expect(await marketplaceApi.listOpenOpportunities()).toEqual({ items: [], hasNext: null, total: null })
  get.mockRestore()
})

import { toServerFilters } from '@/entities/opportunity'
test('one subject / one grade filter on the server by catalog id; several stay client-side', () => {
  const lookup = {
    subjects: new Map([['u-math-old', { code: 'MATH', active: false }], ['u-math', { code: 'MATH', active: true }], ['u-phys', { code: 'PHYSICS', active: true }]]),
    grades: new Map([['u-g8', { code: 'GRADE_8', active: true }]]),
  }
  const catalogs = { subjects: [{ id: 'math', code: 'MATH' }, { id: 'physics', code: 'PHYSICS' }], grades: [{ id: '8', code: 'GRADE_8' }] }
  expect(toServerFilters({ subjects: ['math'], grade: ['8'] }, lookup, catalogs)).toEqual({ subjectId: 'u-math', gradeId: 'u-g8', ready: true })
  expect(toServerFilters({ subjects: ['math', 'physics'], grade: [] }, lookup, catalogs)).toEqual({ subjectId: null, gradeId: null, ready: true })
  // Catalog still loading: wait (one request with the final filters); catalog failed: client-side only.
  expect(toServerFilters({ subjects: ['math'], grade: '8' }, { isPending: true, subjects: lookup.subjects }, catalogs)).toMatchObject({ ready: false })
  expect(toServerFilters({ subjects: ['math'], grade: '8' }, { isPending: true, isError: true }, catalogs)).toEqual({ subjectId: null, gradeId: null, ready: true })
})

import { isDuplicateOfferError } from '@/entities/opportunity'
test('FIX-22: only Marketplace 409 DUPLICATE is a duplicate offer', () => {
  const problem = (status, code) => ({ response: { status, data: { code } } })
  expect(isDuplicateOfferError(problem(409, 'DUPLICATE'))).toBe(true)
  expect(isDuplicateOfferError(problem(409, 'CONFLICT'))).toBe(false)
  expect(isDuplicateOfferError(problem(422, 'DUPLICATE'))).toBe(false)
})
