import { useRef, useState, useSyncExternalStore } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import * as profileApi from '@/entities/profile/api/profileApi'
import { getCurrentAccount } from '@/entities/session/api/sessionApi'
import { isAborted, isProfileNotReady } from '@/entities/profile/model/profileErrors'

// Every Profile cache entry lives under ['profile', <userId>, ...]: the user ID is the
// access token subject (`sub`, the same userId Profile returns). It is read only to scope
// the cache, never trusted for authorization (the Backend checks the token).
export const PROFILE_ROOT = 'profile'
export const profileKeys = Object.freeze({
  all: [PROFILE_ROOT],
  user: userId => [PROFILE_ROOT, userId],
  me: userId => [PROFILE_ROOT, userId, 'me'],
  educations: userId => [PROFILE_ROOT, userId, 'educations'],
  avatar: (userId, path, version) => [PROFILE_ROOT, userId, 'avatar', path, version],
  // Identity account (email) is user-scoped too, so it lives under the same reset root.
  account: userId => [PROFILE_ROOT, userId, 'account'],
  locations: () => [PROFILE_ROOT, 'locations'],
  publicTutor: (userId, tutorUserId) => [PROFILE_ROOT, userId, 'public-tutor', tutorUserId],
  publicLearner: (userId, learnerUserId) => [PROFILE_ROOT, userId, 'public-learner', learnerUserId],
})

export function getTokenSubject(token) {
  if (typeof token !== 'string') return null
  const part = token.split('.')[1]
  if (!part) return null
  try {
    const json = JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=')))
    return typeof json.sub === 'string' && json.sub ? json.sub : null
  } catch { return null }
}

export const getSessionUserId = () => getTokenSubject(tokenStore.access)
const subscribeSession = listener => tokenStore.subscribe(listener)
export const useSessionUserId = () => useSyncExternalStore(subscribeSession, getSessionUserId, getSessionUserId)

// Requests started by mutations are aborted when the session changes (queries are
// cancelled through TanStack Query's own AbortSignal).
const inFlight = new Set()
function sessionScoped(run) {
  const controller = new AbortController()
  inFlight.add(controller)
  return Promise.resolve().then(() => run(controller.signal)).finally(() => inFlight.delete(controller))
}

// Clears every Profile cache entry and aborts Profile requests when a session starts or ends,
// or when another tab switches to a different account. Returns the unsubscribe function.
export function bindProfileSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if ((cause === 'storage' || cause === 'rotate') && next === subject) return // refresh rotation in another tab
    subject = next
    for (const controller of inFlight) controller.abort()
    inFlight.clear()
    queryClient.cancelQueries({ queryKey: profileKeys.all })
    queryClient.removeQueries({ queryKey: profileKeys.all })
  })
}

// Provisioning (Kafka) may lag registration: PROFILE_NOT_READY is retried for ~30 s.
const PROVISIONING_RETRIES = 20
export function profileRetry(failureCount, error) {
  if (isAborted(error) || error?.code === profileApi.LOCATION_PAGE_LIMIT) return false
  if (isProfileNotReady(error)) return failureCount < PROVISIONING_RETRIES
  const status = error?.response?.status
  return (!status || status >= 500) && failureCount < 1
}
export const profileRetryDelay = (attempt, error) => (isProfileNotReady(error) ? 1500 : Math.min(1000 * 2 ** attempt, 4000))

export function useCurrentAccount() {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: profileKeys.account(userId),
    queryFn: ({ signal }) => getCurrentAccount({ signal }),
    enabled: Boolean(userId),
    retry: profileRetry,
    staleTime: 5 * 60_000,
  }, appQueryClient)
}

// watchTutorApplication: while a tutor application is under review (PENDING) the profile is read
// again every TUTOR_REVIEW_POLL_MS (visible tab only), so the decision shows without a reload.
export const TUTOR_REVIEW_POLL_MS = 3_000
export function useMyProfile({ watchTutorApplication = false } = {}) {
  const userId = useSessionUserId()
  const query = useQuery({
    queryKey: profileKeys.me(userId),
    queryFn: ({ signal }) => profileApi.getMyProfile({ signal }),
    enabled: Boolean(userId),
    retry: profileRetry,
    retryDelay: profileRetryDelay,
    staleTime: 30_000,
    refetchInterval: watchTutorApplication ? ({ state }) => (state.data?.tutor?.verificationStatus === 'PENDING' ? TUTOR_REVIEW_POLL_MS : false) : false,
    refetchIntervalInBackground: false,
  }, appQueryClient)
  const provisioning = (query.isPending && isProfileNotReady(query.failureReason)) || isProfileNotReady(query.error)
  return { ...query, userId, profile: query.data ?? null, provisioning }
}

// All pages of /locations (see listAllLocations). A failure on any page fails the list as a
// whole, so a partial list is never offered as the complete one.
export function useLocations({ enabled = true } = {}) {
  return useQuery({
    queryKey: profileKeys.locations(),
    queryFn: ({ signal }) => profileApi.listAllLocations({ signal }),
    enabled,
    retry: profileRetry,
    staleTime: 5 * 60_000,
  }, appQueryClient)
}

export function useEducations() {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: profileKeys.educations(userId),
    queryFn: ({ signal }) => profileApi.listEducations({ signal }),
    enabled: Boolean(userId),
    retry: profileRetry,
    retryDelay: profileRetryDelay,
  }, appQueryClient)
}

// Signed avatar links carry `expiresAt`; the link is refreshed shortly before it expires and
// whenever the image fails to load (expired while the tab slept). The storage host is never
// assumed: whatever URL the Backend signs is used, if it is http(s).
const AVATAR_REFRESH_MARGIN_MS = 30_000
const AVATAR_FALLBACK_TTL_MS = 60_000
export function avatarRefreshDelay(link, now = Date.now()) {
  const expires = Date.parse(link?.expiresAt ?? '')
  if (!Number.isFinite(expires)) return AVATAR_FALLBACK_TTL_MS
  return Math.max(5_000, expires - now - AVATAR_REFRESH_MARGIN_MS)
}
export const isAvatarLinkFresh = (link, now = Date.now()) => avatarRefreshDelay(link, now) > 5_000

export function useAvatarImage(profile) {
  const userId = useSessionUserId()
  const path = profile?.avatarUrl ?? null
  const query = useQuery({
    queryKey: profileKeys.avatar(userId, path, profile?.updatedAt),
    queryFn: ({ signal }) => profileApi.getAvatarLink(path, { signal }),
    enabled: Boolean(userId && path),
    retry: false,
    staleTime: query => (isAvatarLinkFresh(query.state.data) ? avatarRefreshDelay(query.state.data) : 0),
    refetchInterval: query => (query.state.data ? avatarRefreshDelay(query.state.data) : false),
    refetchOnWindowFocus: query => !isAvatarLinkFresh(query.state.data),
  }, appQueryClient)
  const url = path ? safeImageUrl(query.data?.url) : null
  const [brokenUrl, setBrokenUrl] = useState(null)
  const failures = useRef(0)
  // The browser could not load the signed link (expired while the tab slept, or revoked):
  // fetch a fresh link once; if that one fails too, fall back to initials. A successful load
  // resets the budget, so a later expiry is retried again.
  const onError = () => {
    if (!url) return
    if (failures.current >= 1) { setBrokenUrl(url); return }
    failures.current += 1
    const failed = url
    // A link re-signed within the same second can be identical; the browser would not retry it.
    query.refetch().then(result => { if (result.data?.url === failed) setBrokenUrl(failed) })
  }
  const onLoad = () => { failures.current = 0 }
  return { src: url && url !== brokenUrl ? url : null, onError, onLoad }
}

// Only absolute http(s) links from the Backend are rendered as an image source.
export function safeImageUrl(url) {
  try { return ['http:', 'https:'].includes(new URL(url).protocol) ? url : null } catch { return null }
}

// Mutations write to the cache only if the session that started them is still current.
export function profileMutationOptions(mutate, { setsProfile = false, educations = false } = {}, queryClient = appQueryClient) {
  return {
    mutationFn: async variables => {
      const epoch = tokenStore.epoch
      const userId = getSessionUserId()
      if (!userId) throw new Error('Not signed in')
      const result = await sessionScoped(signal => mutate(variables, { signal }))
      return { result, epoch, userId }
    },
    onSuccess: ({ result, epoch, userId }) => {
      if (epoch !== tokenStore.epoch || userId !== getSessionUserId()) return
      if (setsProfile && result) queryClient.setQueryData(profileKeys.me(userId), result)
      else queryClient.invalidateQueries({ queryKey: profileKeys.me(userId) })
      if (educations) queryClient.invalidateQueries({ queryKey: profileKeys.educations(userId) })
    },
  }
}

export const PROFILE_MUTATIONS = Object.freeze({
  updateProfile: [(patch, options) => profileApi.updateMyProfile(patch, options), { setsProfile: true }],
  uploadAvatar: [(file, options) => profileApi.uploadAvatar(file, options)],
  deleteAvatar: [(_, options) => profileApi.deleteAvatar(options)],
  createEducation: [(education, options) => profileApi.createEducation(education, options), { educations: true }],
  updateEducation: [({ id, patch }, options) => profileApi.updateEducation(id, patch, options), { educations: true }],
  deleteEducation: [(id, options) => profileApi.deleteEducation(id, options), { educations: true }],
  // Tutor extension: GET /profiles/me returns the whole tutor section, so every change refetches it.
  updateTutor: [(tutor, options) => profileApi.updateMyProfile({ tutor }, options), { setsProfile: true }],
  createExperience: [(experience, options) => profileApi.createExperience(experience, options)],
  updateExperience: [({ id, patch }, options) => profileApi.updateExperience(id, patch, options)],
  deleteExperience: [(id, options) => profileApi.deleteExperience(id, options)],
  setRate: [({ billingUnit, amount }, options) => profileApi.setRate(billingUnit, amount, options)],
  deleteRate: [(billingUnit, options) => profileApi.deleteRate(billingUnit, options)],
  setTeachingAreas: [(locationIds, options) => profileApi.setTeachingAreas(locationIds, options)],
  createCertificate: [(certificate, options) => profileApi.createCertificate(certificate, options)],
  updateCertificate: [({ id, patch }, options) => profileApi.updateCertificate(id, patch, options)],
  replaceCertificateFile: [({ id, file }, options) => profileApi.replaceCertificateFile(id, file, options)],
  deleteCertificate: [(id, options) => profileApi.deleteCertificate(id, options)],
  requestTutorVerification: [(_, options) => profileApi.requestTutorVerification(options)],
  requestCertificateVerification: [(id, options) => profileApi.requestCertificateVerification(id, options)],
})
const useProfileMutation = name => useMutation(profileMutationOptions(...PROFILE_MUTATIONS[name]), appQueryClient)

export const useUpdateMyProfile = () => useProfileMutation('updateProfile')
export const useUploadAvatar = () => useProfileMutation('uploadAvatar')
export const useDeleteAvatar = () => useProfileMutation('deleteAvatar')
export const useCreateEducation = () => useProfileMutation('createEducation')
export const useUpdateEducation = () => useProfileMutation('updateEducation')
export const useDeleteEducation = () => useProfileMutation('deleteEducation')
export const useTutorProfileMutation = name => useProfileMutation(name)

// Public learner profile (GET /api/v1/learners/{id}); 404 does not say why (see usePublicPerson).
export function usePublicLearner(learnerUserId) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: profileKeys.publicLearner(userId, learnerUserId),
    queryFn: ({ signal }) => profileApi.getPublicLearner(learnerUserId, { signal }),
    enabled: Boolean(userId && learnerUserId),
    retry: (count, error) => error?.response?.status !== 404 && profileRetry(count, error),
    staleTime: 60_000,
  }, appQueryClient)
}

// Name and photo of another user from their public Profile (tutor or learner). `hidden` is true
// when the Profile Service answers 404 (reason not given): callers show a neutral label, never
// an invented name.
export function usePublicPerson(personUserId, kind) {
  const tutor = usePublicTutor(kind === 'tutor' ? personUserId : null)
  const learner = usePublicLearner(kind === 'learner' ? personUserId : null)
  const query = kind === 'tutor' ? tutor : learner
  const data = query.data ?? null
  const avatar = useAvatarImage(data ? { avatarUrl: data.avatarUrl, updatedAt: null } : null)
  return {
    name: data?.fullName?.trim() || null,
    avatar,
    isPending: query.isPending && query.fetchStatus !== 'idle',
    // 404: the Profile Service did not return this profile. The API does not say why (not
    // published, no profile for that role, no such user), so callers stay neutral. Any other
    // failure is a load error and is never shown as an unavailable profile.
    hidden: query.error?.response?.status === 404,
    failed: query.isError && query.error?.response?.status !== 404,
    retry: () => query.refetch(),
  }
}

// Name line for a person card: the name, or what is actually known about why there is none.
export function personDisplayName(person, label) {
  if (person.name) return person.name
  if (person.isPending) return 'Loading…'
  if (person.failed) return `Couldn’t load ${label.toLowerCase()} profile`
  return `${label} · profile unavailable`
}

// Public tutor profile (GET /api/v1/tutors/{id}); 404 does not say why (see usePublicPerson).
export function usePublicTutor(tutorUserId) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: profileKeys.publicTutor(userId, tutorUserId),
    queryFn: ({ signal }) => profileApi.getPublicTutor(tutorUserId, { signal }),
    enabled: Boolean(userId && tutorUserId),
    retry: (count, error) => error?.response?.status !== 404 && profileRetry(count, error),
    staleTime: 60_000,
  }, appQueryClient)
}
