import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { RequestDetailsModal } from '@/pages/my-requests/ui/RequestDetailsModal'
import { describeRequest } from '@/pages/my-requests/model/requestView'
import { normalizeOpportunity } from '@/entities/opportunity'
import { toCatalogLookup } from '@/entities/skill'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

// My Requests shows Marketplace opportunities (Phase 2C.1): Backend fields only, subject and grade
// names from the Skill catalog, no editing of real requests.
const SUBJECT = '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e5f'
const GRADE = '6b2f1a3d-4e5c-4d7b-9f0a-1b2c3d4e5f60'
const lookup = {
  subjects: toCatalogLookup([{ id: SUBJECT, name: 'Math', status: 'ACTIVE' }]),
  grades: toCatalogLookup([{ id: GRADE, name: 'Grade 6', status: 'INACTIVE' }]),
}
const dto = changes => ({
  id: '7c3a2b4e-5f6d-4e8c-8a1b-2c3d4e5f6071', learnerUserId: '11111111-1111-4111-8111-111111111111', subjectId: SUBJECT, gradeId: GRADE,
  title: 'Toán · Grade 6', description: 'Ôn thi.\nTập trung đại số.', teachingMode: 'BOTH', province: 'Đà Nẵng', district: 'Hải Châu',
  onlinePlatform: 'Google Meet', feeAmount: null, feeUnit: null, feeNegotiable: false, status: 'OPEN',
  timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '20:00:00' }], createdAt: '2026-11-29T03:00:00Z', updatedAt: '2026-11-29T03:00:00Z', ...changes,
})
const render = changes => {
  const request = normalizeOpportunity(dto(changes))
  return renderToStaticMarkup(<RequestDetailsModal request={request} view={describeRequest(request, lookup)} onClose={() => {}} />)
}

describe('request details modal (Marketplace data)', () => {
  test('shows Backend fields, resolves catalog names and keeps ids out of the page', () => {
    const markup = render()
    for (const value of ['Math', 'Grade 6 (no longer offered)', 'Open', 'Hybrid', 'Hải Châu, Đà Nẵng', 'Google Meet', 'Mon', '18:00', '20:00', '29 Nov 2026', 'Ôn thi.', 'Tập trung đại số.', 'Close dialog']) {
      expect(markup).toContain(value)
    }
    for (const value of [SUBJECT, GRADE, 'learnerUserId', '11111111-1111-4111-8111-111111111111']) expect(markup).not.toContain(value)
    expect(markup).toContain('<dialog')
  })

  test('never shows a made-up fee and shows a stored one as stored', () => {
    // No stored fee: no amount or currency is shown. A stored fee is shown as stored (TutorNET amounts are VND).
    expect(render()).not.toMatch(/₫|VND|\d+k/)
    expect(render({ feeAmount: 200000, feeUnit: 'SESSION', feeNegotiable: true })).toContain('200,000 VND / session (negotiable)')
    expect(render({ feeNegotiable: true })).toContain('Negotiable')
  })

  test.each(['OPEN', 'CLOSED', 'CANCELLED'])('offers no editing for a real %s request', status => {
    expect(render({ status })).not.toContain('Edit Request')
  })

  test('maps statuses and handles optional fields without inventing values', () => {
    expect(render({ status: 'CANCELLED' })).toContain('Cancelled')
    const minimal = render({ province: null, district: null, onlinePlatform: null, timePreferences: [], description: '', subjectId: '00000000-0000-4000-8000-000000000000' })
    expect(minimal).toContain('Not specified')
    expect(minimal).toContain('Unknown subject')
    expect(minimal).toContain('No description provided.')
    expect(minimal).not.toContain('Invalid Date')
  })
})
