import { useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { LearnerProfileForm } from '@/features/learner-profile-setup'
import {
  ProfileStatus, avatarFileError, getFieldErrors, getLearnerCompletion, getProfileErrorMessage, serverFieldErrors, toLearnerPatch, toLearnerValues,
  toLocationOptions, useLocations, useMyProfile, useUpdateMyProfile, useUploadAvatar,
} from '@/entities/profile'
import { ConfirmDialog } from '@/shared/ui'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'

// Learner profile → PATCH /api/v1/profiles/me (learner.currentGrade, locationId) and an
// optional avatar upload (PUT /api/v1/profiles/me/avatar). No local fallback.
export function LearnerProfileEditor({ next }) {
  const query = useMyProfile()
  if (!query.profile) return <ProfileStatus query={query} className="mb-6" />
  return <LoadedLearnerProfileEditor key={query.userId} profile={query.profile} next={next} />
}

function LoadedLearnerProfileEditor({ profile, next }) {
  const baseline = useMemo(() => toLearnerValues(profile), [profile])
  const [values, setValues] = useState(baseline)
  const [serverError, setServerError] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [notice, setNotice] = useState(null)
  // Bumped after a fully successful save: the form remounts from the saved Profile, which also
  // clears the uploaded photo (and its preview), so nothing saved still counts as unsaved.
  const [savedVersion, setSavedVersion] = useState(0)
  const allowNavigation = useRef(false)
  const navigate = useNavigate()
  const update = useUpdateMyProfile()
  const upload = useUploadAvatar()
  const locations = useLocations()
  const submitting = update.isPending || upload.isPending
  const dirty = values.grade !== baseline.grade || values.location !== baseline.location || Boolean(values.photo)
  const blocker = useUnsavedNavigation(dirty, allowNavigation)
  async function save(submitted) {
    setServerError(''); setNotice(null); setFieldErrors({})
    const fail = (error, prefix = '') => { setFieldErrors(serverFieldErrors(getFieldErrors(error), { aliases: { locationId: 'location' } })); setServerError(`${prefix}${getProfileErrorMessage(error)}`) }
    let saved
    try { saved = (await update.mutateAsync(toLearnerPatch(submitted))).result } catch (error) { fail(error); return }
    if (submitted.photo) {
      // The details are saved; only the photo failed, so it stays selected (still unsaved).
      try { await upload.mutateAsync(submitted.photo) } catch (error) { fail(error, 'Learner details saved, but the photo was not uploaded. '); return }
    }
    const completion = getLearnerCompletion(saved)
    if (completion.complete) { allowNavigation.current = true; navigate(next, { replace: true }); return }
    const savedValues = toLearnerValues(saved)
    setValues({ grade: savedValues.grade, location: savedValues.location, photo: null })
    setSavedVersion(version => version + 1)
    // Full name is edited in My Profile → Personal Information; grade is on this form.
    setNotice(`Learner details saved. ${completion.status}${completion.missing.includes('fullName') ? ' (add your full name in My Profile).' : '.'}`)
  }
  return <>
    <LearnerProfileForm key={savedVersion} initialValues={baseline} onValuesChange={setValues} onSuccess={save} isSubmitting={submitting} serverError={serverError} serverFieldErrors={fieldErrors} notice={notice} validatePhoto={avatarFileError}
      locations={{ options: toLocationOptions(locations.data), pending: locations.isPending, error: locations.isError ? getProfileErrorMessage(locations.error) : '' }} />
    <ConfirmDialog open={blocker.state === 'blocked'} title="Discard unsaved learner profile changes?" confirmLabel="Discard" cancelLabel="Keep editing" onConfirm={() => blocker.proceed?.()} onCancel={() => blocker.reset?.()} />
    {blocker.guard}
  </>
}
