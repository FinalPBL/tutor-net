import { Link } from 'react-router-dom'
import { useMockOnboarding, TUTOR_APPLICATION } from '@/entities/onboarding'
import { getLearnerCompletion, useMyProfile } from '@/entities/profile'
import { Card } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

export function LearnerDashboardActions() {
  const preview = useMockOnboarding()
  const { profile } = useMyProfile()
  const completion = profile ? getLearnerCompletion(profile) : null
  return (
    <Card className="mb-4">
      <h1 className="text-2xl font-semibold">Your Learner Dashboard</h1>
      <p className="mb-5 mt-2 text-sm text-neutral-600">Explore TutorNET now. Complete your learner profile when you are ready to find tutors or post a learning request.</p>
      <div className="flex flex-wrap gap-3">
        <Link to={ROUTES.findTutors} className={getPillButtonClassName({ variant: 'solid' })}>Find Tutors</Link>
        <Link to={ROUTES.createLearningRequest} className={getPillButtonClassName()}>Post Learning Request</Link>
        <Link to={ROUTES.becomeTutor} className={getPillButtonClassName()}>{[TUTOR_APPLICATION.SUBMITTED, TUTOR_APPLICATION.APPROVED, TUTOR_APPLICATION.REJECTED].includes(preview?.tutorApplication) ? 'View tutor application' : 'Become a Tutor'}</Link>
      </div>
      <Link to={ROUTES.me} className="mt-4 inline-block text-sm font-medium text-primary underline">My Profile</Link>
      <p className="mt-4 text-xs text-neutral-500">Learner profile: {!completion ? 'Loading…' : `${completion.status} (${completion.summary})${completion.complete ? '' : ' — optional for browsing the Dashboard'}`}</p>
    </Card>
  )
}
