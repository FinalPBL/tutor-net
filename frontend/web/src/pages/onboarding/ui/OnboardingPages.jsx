import '@/shared/ui/accountPresentation.css'
import { useEffect } from 'react'
import { isLoggedIn } from '@/entities/session'
import { Link, Navigate, useSearchParams } from 'react-router-dom'
import { useMockOnboarding, startAuthenticatedTutorDemo, ONBOARDING_STATUS as STATUS, TUTOR_APPLICATION, startMockTutorApplication, reviewMockTutorApplication, reopenMockTutorApplication } from '@/entities/onboarding'
import { LearnerProfileEditor } from '@/features/edit-profile/ui/LearnerProfileEditor'
import { TutorApplicationEditor } from '@/features/tutor-application/ui/TutorApplicationEditor'
import { AuthLayout } from '@/widgets/auth-layout'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { Badge, CheckIcon, ChevronDownIcon, ClockIcon, Card, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'

export function OnboardingGuard({ children, verification = false, tutorApplication = false }) {
  const state = useMockOnboarding()
  const authenticatedDemo = tutorApplication && isLoggedIn()
  useEffect(() => { if (authenticatedDemo) startAuthenticatedTutorDemo() }, [authenticatedDemo])
  if (authenticatedDemo) return state ? children : <p role="status" className="p-6 text-sm text-neutral-600">Opening Demo Mode…</p>
  if (!state) return <Navigate to={ROUTES.register} replace />
  if (!verification && state.status === STATUS.REGISTERED_UNVERIFIED) return <Navigate to={ROUTES.verify} replace />
  return children
}

export function LearnerCompletionPage() {
  const state = useMockOnboarding()
  const [params] = useSearchParams()
  const next = params.get('next') === 'find-tutors' ? ROUTES.findTutors : params.get('next') === 'create-request' ? ROUTES.createLearningRequest : params.get('next') === 'profile' ? ROUTES.me : ROUTES.home
  return (
    <AuthLayout step={1} totalSteps={1} headline="Tell us what you want to learn." description="Add your learning details when you are ready to find a tutor or post a request." footer="Mock profile only. No profile data is sent to a server.">
      <Link to={ROUTES.home} className="mb-6 inline-block text-sm text-primary underline">Back to Dashboard</Link>
      <p className="mb-5 text-xs text-neutral-600">UI preview: unfinished form details reset after refresh. Saved text remains in this mock browser session; photos are not saved.</p>
      <LearnerProfileEditor initialValues={state?.learnerProfile ?? undefined} next={next} />
    </AuthLayout>
  )
}

export function BecomeTutorPage() {
  const state = useMockOnboarding()
  return (
    <AuthLayout showProgress={false} className="tutor-onboarding-presentation" step={1} totalSteps={1} headline="Share your knowledge as a tutor." description="Apply to add Tutor mode to your existing TutorNET account." footer="UI preview only. This is not tutor approval or real authorization.">
      {![TUTOR_APPLICATION.SUBMITTED, TUTOR_APPLICATION.APPROVED, TUTOR_APPLICATION.REJECTED].includes(state?.tutorApplication) && <>
      <p role="status" className="mb-5 rounded-xl border border-primary/20 bg-primary/5 px-4 py-3 text-sm text-primary"><strong>Demo Mode{state?.tutorApplication === TUTOR_APPLICATION.DRAFT ? ' · Draft' : ''}</strong> — local draft and simulated application only. Your account information and permissions stay unchanged. {state?.tutorApplication === TUTOR_APPLICATION.DRAFT && 'Save before leaving to keep your text after refresh. Photos are local previews and are not saved.'}</p>
      <nav aria-label="Onboarding navigation" className="mb-6 flex flex-wrap items-center gap-x-5 gap-y-2 border-b border-stone-200 pb-4">
        <Link to={ROUTES.home} className="inline-flex min-h-9 items-center text-sm text-stone-500 underline">Back to Dashboard</Link>
        <Link to={ROUTES.me} className="inline-flex min-h-9 items-center text-sm font-semibold text-primary underline">Back to My Profile</Link>
      </nav>
      </>}
      {state?.tutorApplication === TUTOR_APPLICATION.NONE && <Card>
        <h2 className="text-3xl font-medium">Become a Tutor</h2>
        <p className="my-5 text-sm leading-relaxed text-neutral-600">Complete your teaching profile to submit a simulated tutor application. Review outcomes change only this demo application. Your account roles and permissions stay unchanged.</p>
        <p className="mb-4 text-sm text-neutral-600">Prepare your name, location, subjects, grades and teaching experience. Education, availability and expected rate are optional; documents are not required.</p><PillButton variant="solid" onClick={startMockTutorApplication}>Apply to Become a Tutor</PillButton>
      </Card>}
      {state?.tutorApplication === TUTOR_APPLICATION.DRAFT && <TutorApplicationEditor key={state.email} preview={state} />}
      {[TUTOR_APPLICATION.SUBMITTED, TUTOR_APPLICATION.APPROVED, TUTOR_APPLICATION.REJECTED].includes(state?.tutorApplication) && <>
      <Card className="tutor-application-result rounded-2xl p-5 sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex min-w-0 items-center gap-3">
            {state.tutorApplication === TUTOR_APPLICATION.SUBMITTED && <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-green-50 text-green-700"><CheckIcon size="button" /></span>}
            <h2 className="text-2xl font-semibold tracking-tight">{{ SUBMITTED: 'Application submitted', APPROVED: 'Tutor Application Approved', REJECTED: 'Application Rejected' }[state.tutorApplication]}</h2>
          </div>
          {state.tutorApplication === TUTOR_APPLICATION.SUBMITTED && <Badge className="bg-amber-50 text-amber-800" >Under review</Badge>}
        </div>
        <p role="status" className="mt-3 text-sm leading-relaxed text-stone-600">{{ SUBMITTED: 'Awaiting review (simulation).', APPROVED: 'Learner + Tutor badges are available in this demo only. No authentication permissions changed.', REJECTED: state.rejectionReason }[state.tutorApplication]}</p>
        {state.submittedAt && <p className="mt-3 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs leading-5 text-stone-500"><ClockIcon size="small" /><span>Submitted</span><time dateTime={state.submittedAt} className="font-medium text-stone-700">{new Date(state.submittedAt).toLocaleString()}</time></p>}
        <div className="my-5 rounded-lg bg-stone-50 px-3 py-2.5 text-xs leading-relaxed text-stone-500"><strong className="font-semibold text-stone-700">Demo Mode</strong> — local application only. No application was sent to a server. Your account information and permissions stay unchanged. Submission alone never grants Tutor access.</div>
        <details className="group rounded-xl border border-stone-200 bg-white open:bg-stone-50/50"><summary className="flex min-h-12 cursor-pointer list-none items-center justify-between gap-3 rounded-xl px-4 py-3 text-sm font-semibold text-stone-800 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary [&::-webkit-details-marker]:hidden">{state.tutorApplication === TUTOR_APPLICATION.REJECTED ? 'View Feedback' : 'View Application Details'}<ChevronDownIcon size="small" className="h-4 w-4 shrink-0 text-stone-500 group-open:rotate-180" /></summary>
          {state.tutorApplication === TUTOR_APPLICATION.REJECTED && <p className="mt-3 text-sm text-red-700">{state.rejectionReason}</p>}
          <dl className="mx-4 mb-4 grid gap-x-6 gap-y-4 border-t border-stone-200 pt-4 text-sm sm:grid-cols-2">{Object.entries(state.tutorDraft).filter(([, value]) => String(value)).map(([key, value]) => <div key={key} className="min-w-0"><dt className="text-xs font-medium text-stone-500">{{ fullName: 'Full name', location: 'Location', headline: 'Headline', bio: 'Introduction', subjects: 'Subjects', grades: 'Education levels', teachingMode: 'Teaching mode', experienceYears: 'Years of experience', teachingAreas: 'Teaching locations', education: 'Education', certifications: 'Certifications', achievements: 'Achievements', availability: 'Availability', hourlyRate: 'Expected hourly rate (VND)' }[key]}</dt><dd className="mt-1 break-words leading-relaxed text-stone-800">{Array.isArray(value) ? value.join(', ') : value}</dd></div>)}</dl>
        </details>
        {state.tutorApplication === TUTOR_APPLICATION.APPROVED && <p className="mb-4 font-semibold text-primary">Tutor Profile (demo): {state.tutorDraft.headline}</p>}
        <div className="mt-5 flex flex-col gap-2 border-t border-stone-200 pt-4 sm:flex-row sm:flex-wrap sm:items-center sm:gap-4">
          {state.tutorApplication === TUTOR_APPLICATION.REJECTED && <PillButton className="min-h-11 px-4" onClick={reopenMockTutorApplication}>Edit and Resubmit</PillButton>}
          <Link to={ROUTES.home} className={getPillButtonClassName({ variant: 'solid', className: 'inline-flex min-h-11 items-center justify-center px-5' })}>Go to Dashboard</Link>
          <Link to={ROUTES.me} className="inline-flex min-h-11 items-center justify-center text-sm font-semibold text-primary underline underline-offset-4">Back to My Profile</Link>
        </div>
      </Card>
        {import.meta.env.DEV && state?.tutorApplication === TUTOR_APPLICATION.SUBMITTED && <details className="mt-4 rounded-xl border border-dashed border-stone-300 bg-stone-50 p-4 text-stone-500"><summary className="cursor-pointer text-xs font-semibold focus-visible:outline-2 focus-visible:outline-primary">Developer Demo Panel — review outcomes</summary><p className="my-3 text-xs">UI simulation only; no real roles or authentication are changed.</p><div className="flex flex-wrap gap-3"><PillButton onClick={() => reviewMockTutorApplication(TUTOR_APPLICATION.APPROVED)}>Simulate Approved</PillButton><PillButton onClick={() => reviewMockTutorApplication(TUTOR_APPLICATION.REJECTED)}>Simulate Rejected</PillButton></div></details>}
      </>}
    </AuthLayout>
  )
}
