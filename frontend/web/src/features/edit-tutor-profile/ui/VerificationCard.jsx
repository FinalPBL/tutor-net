import { useState } from 'react'
import { ProfileVerificationBadge, ProfileButton } from '@/shared/ui'
import { VERIFICATION_STATUS } from '@/shared/constants'
import { getTutorProfileErrorMessage, useTutorProfileMutation } from '@/entities/profile'
import { VERIFICATION_COPY } from '@/features/edit-tutor-profile/model/tutorProfile'
import { QueryNotice, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// Tutor profile verification (Profile Service). A new or changed tutor profile is PENDING; an
// administrator sets VERIFIED or REJECTED. Only a REJECTED profile can be sent for review again
// (POST /tutor/verification-requests). Visibility and missing fields come from the same response.
export function VerificationCard({ tutor, embedded = false }) {
  const request = useTutorProfileMutation('requestTutorVerification')
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const status = tutor?.verificationStatus
  const copy = VERIFICATION_COPY[status]
  async function resubmit() {
    setNotice(''); setError('')
    try { await request.mutateAsync(); setNotice('Verification requested. Your profile is pending review.') } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }
  const Container = embedded ? 'div' : TutorSection
  return <Container {...(embedded ? { className: 'mt-4 border-t border-stone-200 pt-3', 'aria-label': 'Verification and public visibility' } : { title: 'Verification' })}>
    {!tutor ? <p className="text-sm text-stone-500">Create your tutor profile to start verification.</p> : <>
      {!embedded && <ProfileVerificationBadge status={status}>{copy?.label ?? 'Status unavailable'}</ProfileVerificationBadge>}
      {copy && <p className="mt-2 text-sm text-stone-600">{copy.text}</p>}
      <p className="mt-3 text-sm text-stone-600">Public profile: <span className="font-medium text-stone-800">{tutor.visibility === 'PUBLIC' ? 'Visible to learners' : 'Hidden'}</span></p>
      {tutor.visibility !== 'PUBLIC' && Array.isArray(tutor.missingFields) && tutor.missingFields.length > 0 && <p className="mt-1 text-xs text-stone-500">To show it, add: {tutor.missingFields.map(field => ({ fullName: 'full name', experienceYears: 'years of experience', teachingMode: 'teaching mode' }[field] ?? field)).join(', ')}.</p>}
      {status === VERIFICATION_STATUS.REJECTED && <ProfileButton className="mt-3" variant="solid" disabled={request.isPending} onClick={resubmit}>{request.isPending ? 'Requesting…' : 'Request verification again'}</ProfileButton>}
    </>}
    <QueryNotice notice={notice} error={error} />
  </Container>
}
