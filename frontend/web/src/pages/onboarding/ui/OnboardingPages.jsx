import '@/shared/ui/accountPresentation.css'
import { useState } from 'react'
import { isLoggedIn } from '@/entities/session'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { getCurrentAccount } from '@/entities/session/api/sessionApi'
import { refreshSession, tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { selectApprovedTutorMode } from '@/features/account-mode/model/accountMode'
import { LearnerProfileEditor } from '@/features/edit-profile/ui/LearnerProfileEditor'
import { profileKeys, ProfileStatus, useMyProfile } from '@/entities/profile'
import { TutorApplicationEditor } from '@/features/tutor-application/ui/TutorApplicationEditor'
import { AuthLayout } from '@/widgets/auth-layout'
import { Badge, Card, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'

export function OnboardingGuard({ children }) {
  return isLoggedIn() ? children : <Navigate to={ROUTES.login} replace />
}

export function LearnerCompletionPage() {
  const [params] = useSearchParams()
  const next = params.get('next') === 'find-tutors' ? ROUTES.findTutors : params.get('next') === 'create-request' ? ROUTES.createLearningRequest : params.get('next') === 'profile' ? ROUTES.me : ROUTES.home
  return (
    <AuthLayout step={1} totalSteps={1} headline="Tell us what you want to learn." description="Add your learning details when you are ready to find a tutor or post a request." footer="Saved to your TutorNET profile.">
      <Link to={ROUTES.home} className="mb-6 inline-block text-sm text-primary underline">Back to Dashboard</Link>
      <LearnerProfileEditor next={next} />
    </AuthLayout>
  )
}

export function BecomeTutorPage() {
  const query = useMyProfile({ watchTutorApplication: true })
  const { profile, userId } = query
  const state = profile?.tutor?.verificationStatus
  const navigate = useNavigate()
  const [switching, setSwitching] = useState(false)
  const [message, setMessage] = useState('')

  async function switchToTutor() {
    const epoch = tokenStore.epoch
    setSwitching(true)
    setMessage('')
    try {
      const account = await getCurrentAccount()
      if (tokenStore.epoch !== epoch || account.userId !== userId) return
      if (!account.roles?.includes('TUTOR')) {
        setMessage('Your application is approved. Tutor access is being activated. Try again in a moment.')
        return
      }
      await refreshSession()
      if (tokenStore.epoch !== epoch) return
      const refreshed = await getCurrentAccount()
      if (tokenStore.epoch !== epoch || refreshed.userId !== userId) return
      if (!refreshed.roles?.includes('TUTOR')) {
        setMessage('Tutor access is unavailable. Check again in a moment.')
        return
      }
      queryClient.setQueryData(profileKeys.account(userId), refreshed)
      if (selectApprovedTutorMode(refreshed)) navigate(ROUTES.me)
      else setMessage('Tutor access is being activated. Try again in a moment.')
    } catch {
      if (tokenStore.epoch === epoch) setMessage('Could not activate Tutor mode. Please try again.')
    } finally {
      setSwitching(false)
    }
  }

  return (
    <AuthLayout showProgress={false} className="tutor-onboarding-presentation" step={1} totalSteps={1}
      headline="Share your knowledge as a tutor." description="Apply to add Tutor mode to your TutorNET account.">
      <nav aria-label="Onboarding navigation" className="mb-6 flex flex-wrap gap-5 border-b border-stone-200 pb-4">
        <Link to={ROUTES.home} className="text-sm text-stone-500 underline">Back to Dashboard</Link>
        <Link to={ROUTES.me} className="text-sm font-semibold text-primary underline">Back to My Profile</Link>
      </nav>
      <ProfileStatus query={query} />
      {profile && state !== 'PENDING' && state !== 'VERIFIED' &&
        <TutorApplicationEditor key={userId} profile={profile} />}
      {state === 'PENDING' && <Card>
        <Badge>Under review</Badge>
        <h2 className="mt-3 text-xl font-semibold">Application submitted</h2>
        <p className="my-3 text-sm text-stone-600">An administrator will review your teaching profile.</p>
        <PillButton disabled={query.isFetching} onClick={() => query.refetch()}>Check application status</PillButton>
      </Card>}
      {state === 'VERIFIED' && <Card>
        <Badge>Approved</Badge>
        <h2 className="mt-3 text-xl font-semibold">Tutor Application Approved</h2>
        <p className="my-3 text-sm text-stone-600">Activate Tutor mode to use your teaching workspace.</p>
        <PillButton variant="solid" disabled={switching} onClick={switchToTutor}>Switch to Tutor mode</PillButton>
        {message && <p role="status" className="mt-3 text-sm text-stone-600">{message}</p>}
      </Card>}
    </AuthLayout>
  )
}
