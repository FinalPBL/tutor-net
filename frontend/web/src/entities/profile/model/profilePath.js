import { ROUTES } from '@/shared/config'

// Public profile page of a tutor or learner (Profile GET /tutors/{id} or /learners/{id}).
export const profilePathFor = (userId, kind) => (kind === 'tutor' ? ROUTES.publicTutor(userId) : ROUTES.publicLearner(userId))
