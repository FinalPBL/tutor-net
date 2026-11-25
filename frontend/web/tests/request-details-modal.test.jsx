import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { RequestDetailsModal } from '@/pages/my-requests/ui/RequestDetailsModal'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

describe('request details modal', () => {
  test('shows request fields without tutor matching or offer details', () => {
    const markup = renderToStaticMarkup(<RequestDetailsModal onClose={() => {}} request={{
      id: 'request-123', title: 'Math Â· Grade 6', subjectId: 'math', gradeId: '6',
      status: 'OPEN', teachingMode: 'ONLINE', location: 'Hai Chau',
      rate: { min: 150000, max: 200000, currency: 'VND', unit: 'session' },
      preferredTimes: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }],
      createdAt: 1700000000000, poster: { name: 'Learner One' }, applicantCount: 0,
      description: 'Prepare for exams.\nFocus on algebra.',
      matchedTutor: { name: 'Private tutor match' }, acceptedOffer: { message: 'Private offer' },
    }} />)
    for (const value of ['Math', 'Grade 6', 'OPEN', 'Online', 'Hai Chau', '150,000', '200,000', 'Mon', '18:00', '20:00', 'Created', 'Learner One', 'Prepare for exams.', 'Focus on algebra.', 'Close dialog']) {
      expect(markup).toContain(value)
    }
    for (const value of ['request-123', 'Â', 'Private tutor match', 'Private offer', 'Profile match', 'Send an offer']) expect(markup).not.toContain(value)
    expect(markup).toContain('<dialog')
  })

  test('preserves legitimate accented text and only offers editing for open requests', () => {
    const request = { id: 'hidden-uuid', title: 'Âm nhạc', description: 'Âm thanh · hợp lệ', status: 'OPEN' }
    const render = status => renderToStaticMarkup(<RequestDetailsModal request={{ ...request, status }} onClose={() => {}} onEdit={() => {}} />)
    expect(render('OPEN')).toContain('Âm nhạc')
    expect(render('OPEN')).toContain('Âm thanh · hợp lệ')
    expect(render('OPEN')).toContain('Edit Request')
    expect(render('OPEN')).not.toContain('hidden-uuid')
    expect(render('CLOSED')).not.toContain('Edit Request')
    expect(render('MATCHED')).not.toContain('Edit Request')
  })

  test('handles optional request fields without inventing values', () => {
    const markup = renderToStaticMarkup(<RequestDetailsModal request={{ id: 'minimal', title: 'Tutoring request', status: 'OPEN' }} onClose={() => {}} />)
    expect(markup).toContain('Not specified')
    expect(markup).toContain('No description provided.')
    expect(markup).not.toContain('Invalid Date')
  })
})
