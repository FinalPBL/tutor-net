import '@/shared/ui/accountPresentation.css'
import { isLoggedIn } from '@/entities/session'
import { Link, Navigate, useSearchParams } from 'react-router-dom'
import { LearnerProfileEditor } from '@/features/edit-profile/ui/LearnerProfileEditor'
import { AuthLayout } from '@/widgets/auth-layout'
import { ROUTES } from '@/shared/config'

// Access comes only from a real Identity session. These pages grant nothing.
export function OnboardingGuard({ children }) {
  if (!isLoggedIn()) return <Navigate to={ROUTES.login} replace />
  return children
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
