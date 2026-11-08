import { TEACHING_MODES } from '@/shared/constants'

export const REQUEST_DESCRIPTION_MAX = 500
export const FREE_MONTHLY_REQUEST_LIMIT = 3
export const SUBSCRIPTION_PLANS = Object.freeze({ FREE: 'FREE', PLUS: 'PLUS' })
export const QUOTA_EXCEEDED = 'OPPORTUNITY_QUOTA_EXCEEDED'
export const MOCK_REQUEST_DELAY_MS = 250
export const REQUEST_TIME_RANGES = Object.freeze({
  Morning: { startTime: '09:00', endTime: '11:00' },
  Afternoon: { startTime: '14:00', endTime: '16:00' },
  Evening: { startTime: '18:00', endTime: '20:00' },
})
export const INITIAL_REQUEST = Object.freeze({
  subjectId: '', gradeId: '', teachingMode: TEACHING_MODES.ONLINE, area: '',
  budgetMin: '', budgetMax: '', days: [], times: [], description: '',
})
