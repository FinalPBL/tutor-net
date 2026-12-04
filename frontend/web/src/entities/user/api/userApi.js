import { ROLES, VERIFICATION_STATUS } from '@/shared/constants'
import { isLoggedIn } from '@/entities/session'

// Safe placeholder for a real authenticated account: carries no demo name, avatar, rating,
// tutor role or verified status. Pages overlay the real Profile (entities/profile) where it
// is integrated.
export const INCOMPLETE_PROFILE_USER = {
  id: 'me',
  name: 'TutorNET member',
  initials: 'TN',
  headline: '',
  location: '',
  subjects: [],
  roles: [ROLES.LEARNER],
  verificationStatus: VERIFICATION_STATUS.PENDING,
  grades: [],
  teachingAreas: [],
  teachingModes: [],
  preferredTimes: [],
  rating: null,
  reviewCount: 0,
  isOpenForRequests: false,
  listedRate: null,
  applicationsCount: 0,
  connectionsCount: 0,
  unreadMessages: 0,
  profileStatus: 'INCOMPLETE',
}

export const getCurrentUser = () => {
  const loggedIn = typeof localStorage !== 'undefined' && isLoggedIn()
  // Every session uses the real Identity/Profile path; no demo identity is selected.
  void loggedIn
  return INCOMPLETE_PROFILE_USER
}
export const getSuggestedPeople = () => []
