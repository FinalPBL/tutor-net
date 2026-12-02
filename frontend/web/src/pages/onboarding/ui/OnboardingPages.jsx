import '@/shared/ui/accountPresentation.css'
import { isLoggedIn } from '@/entities/session'
import { Link, Navigate, useSearchParams } from 'react-router-dom'
import { LearnerProfileEditor } from '@/features/edit-profile/ui/LearnerProfileEditor'
import { AuthLayout } from '@/widgets/auth-layout'
import { Badge, Card, PillButton } from '@/shared/ui'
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

export function BecomeTutorPage() {
  return (
    <AuthLayout showProgress={false} className="tutor-onboarding-presentation" step={1} totalSteps={1} headline="Share your knowledge as a tutor." description="Tutor mode will be added to your existing TutorNET account; you keep Learner mode." footer="Nothing on this page is sent to TutorNET or changes your account.">
      <nav aria-label="Onboarding navigation" className="mb-6 flex flex-wrap items-center gap-x-5 gap-y-2 border-b border-stone-200 pb-4">
        <Link to={ROUTES.home} className="inline-flex min-h-9 items-center text-sm text-stone-500 underline">Back to Dashboard</Link>
        <Link to={ROUTES.me} className="inline-flex min-h-9 items-center text-sm font-semibold text-primary underline">Back to My Profile</Link>
      </nav>
      <Card>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-3xl font-medium">Become a Tutor</h2>
          <Badge className="bg-amber-50 text-amber-800">Coming soon</Badge>
        </div>
        <p role="status" className="my-5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-relaxed text-amber-900">
          <strong>Tutor registration is not available yet.</strong> It is waiting for Backend support, so you cannot send an application from TutorNET today and nothing has been submitted for your account. Your account and permissions are unchanged.
        </p>
        <h3 className="text-base font-semibold text-stone-800">What you will need</h3>
        <ul className="mb-5 mt-2 list-disc space-y-1 pl-5 text-sm leading-relaxed text-neutral-600">
          <li>Your full name and location</li>
          <li>The subjects and grade levels you teach</li>
          <li>Teaching mode (online, in person or both) and years of experience</li>
          <li>Optional: education, certificates, availability and expected rate</li>
        </ul>
        <p className="mb-5 text-sm leading-relaxed text-neutral-600">Tutor mode appears in your account only after TutorNET grants the Tutor role. A verified badge on your tutor profile is a separate review that comes later.</p>
        <PillButton variant="solid" disabled>Apply to Become a Tutor — not available yet</PillButton>
      </Card>
    </AuthLayout>
  )
}
