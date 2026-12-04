import { TEACHING_MODES } from '@/shared/constants'

export const REQUEST_DESCRIPTION_MAX = 500
export const MOCK_REQUEST_DELAY_MS = 250
export const REQUEST_TIME_RANGES = Object.freeze({
  Morning: { startTime: '09:00', endTime: '11:00' },
  Afternoon: { startTime: '14:00', endTime: '16:00' },
  Evening: { startTime: '18:00', endTime: '20:00' },
})
export const INITIAL_REQUEST = Object.freeze({
  subjectId: '', gradeId: '', teachingMode: TEACHING_MODES.ONLINE, area: '',
  feeAmount: '', feeUnit: 'SESSION', days: [], times: [], description: '',
})
