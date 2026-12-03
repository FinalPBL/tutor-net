import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getProfileErrorMessage, profileApi, profileKeys, ProfileStatus } from '@/entities/profile'
import { tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { ROUTES } from '@/shared/config'
import { ROLES, TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { Card, PillButton, SelectField, TextField } from '@/shared/ui'
import { CertificatesSection } from '@/features/edit-tutor-profile'
import { fromApiTeachingMode, toApiTeachingMode, validateTeachingDetails } from '@/features/edit-tutor-profile/model/tutorProfile'
import { useSessionRoles } from '@/entities/session'
import { APPLICATION, applicationStatus, canEditApplication, refreshTutorAccess, switchToTutorMode, TUTOR_GRANT_MAX_TRIES, TUTOR_GRANT_RETRY_MS } from '../model/tutorApplication'

const NOTE = 'mt-1 text-sm text-stone-600'

// Teaching details (creates or updates the private DRAFT), then Submit / Resubmit for review.
function ApplicationForm({ profile, userId, status }) {
  const [values, setValues] = useState({
    fullName: profile.fullName ?? '',
    experienceYears: profile.tutor?.experienceYears ?? '',
    teachingMode: fromApiTeachingMode(profile.tutor?.teachingMode),
  })
  const [errors, setErrors] = useState({})
  const [problem, setProblem] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(null)
  const inFlight = useRef(false)
  const key = profileKeys.me(userId)
  const set = name => event => setValues(current => ({ ...current, [name]: event.target.value }))

  async function save(submit) {
    if (inFlight.current) return
    const found = validateTeachingDetails(values)
    if (!values.fullName.trim()) found.fullName = 'Enter your full name.'
    setErrors(found)
    if (Object.keys(found).length) return
    const epoch = tokenStore.epoch
    inFlight.current = true
    setBusy(submit ? 'submit' : 'draft')
    setProblem(''); setNotice('')
    try {
      const saved = await profileApi.updateMyProfile({
        fullName: values.fullName.trim(),
        tutor: { experienceYears: Number(values.experienceYears), teachingMode: toApiTeachingMode(values.teachingMode) },
      })
      if (tokenStore.epoch !== epoch) return
      queryClient.setQueryData(key, saved)
      if (submit) {
        const { verificationStatus } = await profileApi.submitTutorApplication()
        if (tokenStore.epoch !== epoch) return
        queryClient.setQueryData(key, current => current && ({ ...current, tutor: { ...current.tutor, verificationStatus } }))
      } else setNotice('Draft saved. Only you can see it.')
      await queryClient.invalidateQueries({ queryKey: key })
    } catch (failure) {
      if (tokenStore.epoch === epoch) setProblem(getProfileErrorMessage(failure))
    } finally {
      inFlight.current = false
      setBusy(null)
    }
  }

  const rejected = status === APPLICATION.REJECTED
  return (
    <form noValidate onSubmit={event => { event.preventDefault(); save(true) }} className="grid gap-4" aria-labelledby="tutor-application-title">
      <fieldset disabled={Boolean(busy)} className="grid gap-4 sm:grid-cols-2">
        <TextField id="tutor-application-name" label="Full name" required maxLength={150} value={values.fullName} onChange={set('fullName')} error={errors.fullName} className="sm:col-span-2" />
        <TextField id="tutor-application-years" label="Years of experience" type="number" min="0" step="1" required value={values.experienceYears} onChange={set('experienceYears')} error={errors.experienceYears} />
        <SelectField id="tutor-application-mode" label="Teaching mode" required placeholder="Choose a teaching mode" options={TEACHING_MODE_OPTIONS} value={values.teachingMode} onChange={set('teachingMode')} error={errors.teachingMode} />
      </fieldset>
      {problem && <p role="alert" className="text-sm text-red-700">{problem}</p>}
      {notice && <p role="status" className="text-sm text-primary">{notice}</p>}
      <div className="flex flex-wrap justify-end gap-3">
        <PillButton type="button" disabled={Boolean(busy)} onClick={() => save(false)} className="min-h-11 px-5">{busy === 'draft' ? 'Saving…' : 'Save draft'}</PillButton>
        <PillButton type="submit" variant="solid" disabled={Boolean(busy)} className="min-h-11 px-5">{busy === 'submit' ? 'Submitting…' : rejected ? 'Resubmit for review' : 'Submit for review'}</PillButton>
      </div>
    </form>
  )
}

// After approval: the session is refreshed (no sign-out) every TUTOR_GRANT_RETRY_MS while the tab
// is visible until its token carries TUTOR. Permissions update on their own; the mode does not:
// the user chooses Switch to Tutor mode (here or in the Me menu).
function Approved({ userId }) {
  const navigate = useNavigate()
  const granted = useSessionRoles().includes(ROLES.TUTOR)
  const [state, setState] = useState('waiting') // waiting | timeout | failed
  const [round, setRound] = useState(0)
  useEffect(() => {
    if (granted) return undefined
    let cancelled = false
    let timer
    let tries = 0
    const later = () => { timer = setTimeout(check, TUTOR_GRANT_RETRY_MS) }
    async function check() {
      if (cancelled) return
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return later()
      tries += 1
      try {
        const result = await refreshTutorAccess()
        if (cancelled || result !== 'pending') return
        if (tries >= TUTOR_GRANT_MAX_TRIES) setState('timeout')
        else later()
      } catch {
        if (!cancelled) setState('failed')
      }
    }
    check()
    return () => { cancelled = true; clearTimeout(timer) }
  }, [granted, round])
  const switchMode = () => { if (switchToTutorMode(userId)) navigate(ROUTES.me) }
  return <div className="grid gap-3" data-tutor-access={granted ? 'granted' : state}>
    <p className={NOTE}>Your application was approved. Tutor mode is added to this account; you keep Learner mode.</p>
    {granted
      ? <>
        <p role="status" className="text-sm text-stone-600">Tutor mode is ready. You stay in Learner mode until you switch.</p>
        <div><PillButton variant="solid" onClick={switchMode} className="min-h-11 px-5">Switch to Tutor mode</PillButton></div>
      </>
      : <>
        {state === 'waiting' && <p role="status" className="text-sm text-stone-600">Activating Tutor access…</p>}
        {state === 'timeout' && <p role="status" className="text-sm text-stone-600">Tutor access is still being activated. Try again in a moment.</p>}
        {state === 'failed' && <p role="alert" className="text-sm text-red-700">Couldn’t activate Tutor access. Try again.</p>}
        {state !== 'waiting' && <div><PillButton variant="solid" onClick={() => { setState('waiting'); setRound(value => value + 1) }} className="min-h-11 px-5">Try again</PillButton></div>}
      </>}
  </div>
}

const TITLES = {
  [APPLICATION.NONE]: ['Tutor application', 'Add your teaching details, save a draft, then submit it for review. Certificates are optional.'],
  [APPLICATION.DRAFT]: ['Tutor application · Draft', 'Your draft is private. Submit it when it is ready.'],
  [APPLICATION.REJECTED]: ['Application not approved', 'Update your teaching details or certificates, then resubmit.'],
  [APPLICATION.PENDING]: ['Application under review', 'An administrator is reviewing your application. This page updates when there is a decision.'],
  [APPLICATION.VERIFIED]: ['Application approved', null],
}

// The form restarts from the stored profile when the status moves on (e.g. REJECTED after a poll),
// but not for the first Save draft (NONE → DRAFT), which would drop the "Draft saved" notice.
const formKey = status => (status === APPLICATION.NONE ? APPLICATION.DRAFT : status)

export function TutorApplication({ query }) {
  const { profile, userId } = query
  const status = applicationStatus(profile)
  const [title, text] = TITLES[status]
  return (
    <>
      <Card as="section" padding="compact" className="grid gap-4 sm:p-5" aria-labelledby="tutor-application-title" data-application-status={profile ? status : undefined}>
        <div className="min-w-0">
          <h2 id="tutor-application-title" className="text-lg font-semibold text-stone-900">{title}</h2>
          {profile && text && <p className={NOTE}>{text}</p>}
        </div>
        {/* FIX-31: no profile yet is loading, provisioning (409 PROFILE_NOT_READY, retried for a
            bounded time), offline or an error with Try again; never an endless "Loading". */}
        {!profile && <ProfileStatus query={query} />}
        {profile && canEditApplication(status) && <ApplicationForm key={`${userId}:${formKey(status)}`} profile={profile} userId={userId} status={status} />}
        {status === APPLICATION.PENDING && <div><PillButton disabled={query.isFetching} onClick={() => query.refetch()} className="min-h-11 px-5">{query.isFetching ? 'Checking…' : 'Check status'}</PillButton></div>}
        {status === APPLICATION.VERIFIED && <Approved userId={userId} />}
      </Card>
      {profile?.tutor && canEditApplication(status) && <CertificatesSection tutor={profile.tutor} />}
    </>
  )
}
