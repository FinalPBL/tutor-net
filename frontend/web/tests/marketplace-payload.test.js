import { describe, expect, it } from 'vitest'
import { toMarketplacePayload } from '@/features/create-tutor-request/api/createOpportunity'

const base = {
  subjectId: '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31',
  gradeId: '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f',
  title: 'Math Tutor', description: 'Algebra support', teachingMode: 'HYBRID',
  rate: { min: 150000, max: 150000, unit: 'session' }, preferredTimes: [],
}

describe('Marketplace request payload', () => {
  it('maps catalog UUIDs, BOTH teaching mode, numeric fee and time preferences', () => {
    expect(toMarketplacePayload({ ...base, preferredTimes: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }] })).toMatchObject({
      subjectId: base.subjectId, gradeId: base.gradeId, teachingMode: 'BOTH', feeAmount: 150000, feeUnit: 'SESSION',
      timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }],
    })
  })

  it('rejects presentation IDs and ranges instead of fabricating a request', () => {
    expect(() => toMarketplacePayload({ ...base, subjectId: 'math' })).toThrow(/catalog UUID/)
    expect(() => toMarketplacePayload({ ...base, rate: { ...base.rate, max: 180000 } })).toThrow(/one feeAmount/)
  })
})
