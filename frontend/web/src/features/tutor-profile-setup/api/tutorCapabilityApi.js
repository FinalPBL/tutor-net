import { getSessionUserId } from '@/entities/profile/model/profileQueries'
import { api, tokenStore } from '@/shared/api'

const TUTOR_USER_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

function tutorCapabilityPath(userId) {
  if (!TUTOR_USER_ID.test(userId ?? '') || userId !== getSessionUserId()) throw new Error('The tutor session changed.')
  return `/api/v1/tutors/${encodeURIComponent(userId)}`
}

export async function getTutorCapability(userId, signal) {
  const { data } = await api.get(`${tutorCapabilityPath(userId)}/capability`, {
    signal, __expectedSessionEpoch: tokenStore.epoch,
  })
  return data
}

export async function saveTutorTeachingPairs(userId, teachingPairs) {
  const { data } = await api.put(`${tutorCapabilityPath(userId)}/teaching-pairs`, { teachingPairs }, {
    __expectedSessionEpoch: tokenStore.epoch,
  })
  return data
}

export async function saveTutorSkills(userId, skillIds) {
  const { data } = await api.put(`${tutorCapabilityPath(userId)}/skills`, { skillIds }, {
    __expectedSessionEpoch: tokenStore.epoch,
  })
  return data
}
