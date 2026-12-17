import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, tokenStore } from '@/shared/api'
import { getTutorCapability } from '@/features/tutor-profile-setup/api/tutorCapabilityApi'

const ACTOR = '11111111-1111-4111-8111-111111111111'
const jwtFor = sub => `header.${btoa(JSON.stringify({ sub }))}.signature`

beforeEach(() => {
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? jwtFor(ACTOR) : null, setItem() {}, removeItem() {} })
  tokenStore.set(jwtFor(ACTOR), null)
  vi.spyOn(api, 'get').mockResolvedValue({ data: { teachingPairs: [], skillIds: [] } })
})

afterEach(() => {
  vi.restoreAllMocks()
  tokenStore.clear()
  vi.unstubAllGlobals()
})

test('Tutor profile capability reads reject a non-UUID authenticated actor before HTTP', async () => {
  tokenStore.set(jwtFor('sample-user'), null)

  await expect(getTutorCapability('sample-user')).rejects.toThrow('The tutor session changed.')
  expect(api.get).not.toHaveBeenCalled()
})

test('Tutor profile capability reads remain bound to the current authenticated actor', async () => {
  await getTutorCapability(ACTOR)

  expect(api.get).toHaveBeenCalledWith(`/api/v1/tutors/${ACTOR}/capability`, {
    signal: undefined,
    __expectedSessionEpoch: tokenStore.epoch,
  })
})
