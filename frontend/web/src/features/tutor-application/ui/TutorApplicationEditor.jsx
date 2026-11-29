import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { cleanTutor, saveMockTutorDraft, submitMockTutorApplication, getMockOnboarding } from '@/entities/onboarding'
import { TutorProfileForm } from '@/features/tutor-profile-setup'
import { ConfirmDialog } from '@/shared/ui'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'
import { mockDelay } from '@/shared/utils/mockDelay'
import { ROUTES } from '@/shared/config'

// `profileName` is read from the real Profile (read-only prefill for the local draft).
export function TutorApplicationEditor({ preview, profileName = '' }) {
  const [baseline, setBaseline] = useState(() => cleanTutor({ ...preview.tutorDraft, teachingMode: preview.tutorDraft.teachingMode || 'ONLINE', fullName: preview.tutorDraft.fullName || profileName }))
  const [values, setValues] = useState(baseline)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [cancel, setCancel] = useState(false)
  const [busy, setBusy] = useState(false)
  const locked = useRef(false)
  const allowNavigation = useRef(false)
  const navigate = useNavigate()
  const dirty = JSON.stringify(cleanTutor(values)) !== JSON.stringify(baseline) || Boolean(values.photo)
  const blocker = useUnsavedNavigation(dirty && !busy, allowNavigation)
  const save = next => {
    if (saveMockTutorDraft(next)) { setBaseline(cleanTutor(next)); setMessage('Draft saved in this browser session. Photo previews are not saved.'); setError('') }
    else setError('Unable to save this draft. Return to My Profile and reopen your application.')
  }
  async function submit(next) {
    if (locked.current) return
    if (!next.fullName?.trim() || !next.location?.trim() || next.fullName.length > 100 || next.location.length > 100 || (next.hourlyRate && (!Number.isFinite(Number(next.hourlyRate)) || Number(next.hourlyRate) < 0))) { setError('Enter full name, location (max 100 characters each), and a valid non-negative hourly rate.'); return }
    locked.current = true; setBusy(true); setError('')
    await mockDelay(500)
    if (getMockOnboarding()?.email === preview.email && submitMockTutorApplication(next)) return
    locked.current = false; setBusy(false); setError('Unable to submit this application. Please reopen your draft.')
  }
  return <>
    <TutorProfileForm application initialValues={baseline} onValuesChange={setValues} onSaveDraft={save} onCancel={() => dirty ? setCancel(true) : navigate(ROUTES.me)} onSuccess={submit} busy={busy} primaryLabel="Submit Application" />
    {message && <p role="status" className="mt-4 rounded-lg bg-primary/5 px-4 py-3 text-sm leading-relaxed text-primary">{message}</p>}
    {error && <p role="alert" className="mt-4 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm leading-relaxed text-red-600">{error}</p>}
    <ConfirmDialog open={cancel || blocker.state === 'blocked'} title="Leave without saving this draft?" confirmLabel="Discard unsaved changes" cancelLabel="Keep editing"
      onCancel={() => { setCancel(false); blocker.reset?.() }} onConfirm={() => { if (blocker.state === 'blocked') blocker.proceed(); else { allowNavigation.current = true; navigate(ROUTES.me) } }} />
    {blocker.guard}
  </>
}
