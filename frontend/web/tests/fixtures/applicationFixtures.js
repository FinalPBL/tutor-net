import { CURRENCIES, OFFER_STATUS, RATE_UNITS } from '@/shared/constants'

const rate = (min, max = min) => ({ min, max, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION })

export const APPLICATIONS = Object.freeze([
  { id: 'a-1', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-1', title: 'Math Tutor · Grade 8', appliedAgo: 'Applied 2d ago', rate: rate(150000), message: 'I can help with exam preparation.', status: OFFER_STATUS.ACCEPTED },
  { id: 'a-2', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-3', title: 'English Tutor · Grade 6', appliedAgo: 'Applied 5h ago', rate: rate(120000), message: 'I teach conversational English.', status: OFFER_STATUS.PENDING },
  { id: 'a-3', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-6', title: 'Physics Tutor · Grade 9', appliedAgo: 'Applied 1w ago', rate: rate(180000), message: 'Available on weekends.', status: OFFER_STATUS.REJECTED },
])
