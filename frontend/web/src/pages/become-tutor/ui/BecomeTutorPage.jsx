import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { initialsOf, useMyProfile } from '@/entities/profile'
import { ROUTES } from '@/shared/config'
import logo from '@/shared/assets/logo.png'
import { Card, CheckIcon, GraduationCapIcon, PillButton } from '@/shared/ui'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { ProfileBackLink, ProfilePageShell, ProfileSection } from '@/widgets/profile-page'

// Become a Tutor (signed-in): same App Shell and column as My Profile. Tutor registration has no
// API yet (BE-012), so nothing is submitted and no role is granted here; TutorApplicationSlot is
// where the real application form goes once the API exists.

const REQUIREMENTS = [
  'Full name and location',
  'Subjects and grade levels you teach',
  'Teaching mode: online, in person or both',
  'Years of teaching experience',
  'Optional: education, certificates, availability and rate',
]

const STEPS = [
  ['Apply', 'Send your tutor application from this page.'],
  ['Get the Tutor role', 'TutorNET reviews it and adds Tutor mode to your account. You keep Learner mode.'],
  ['Set up your tutor profile', 'Publish your profile and start sending offers. The verified badge is a separate review.'],
]

function Hero() {
  return (
    <section aria-labelledby="become-tutor-title" className="rounded-xl bg-primary p-6 text-white sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-white/15"><GraduationCapIcon className="h-6 w-6" /></span>
        <span className="rounded-full bg-white px-3 py-1 text-xs font-semibold text-primary">Coming soon</span>
      </div>
      <h1 id="become-tutor-title" className="mt-4 text-3xl font-semibold tracking-tight">Become a Tutor</h1>
      <p className="mt-2 max-w-2xl text-[15px] leading-relaxed text-white/90">
        Share what you know with learners on TutorNET. Tutor mode is added to the account you already use.
      </p>
    </section>
  )
}

function Requirements() {
  return (
    <ProfileSection title="What you will need">
      <ul className="space-y-2 text-sm text-stone-700">
        {REQUIREMENTS.map(item => (
          <li key={item} className="flex gap-2"><CheckIcon className="mt-0.5 h-4 w-4 shrink-0 text-primary" /><span className="min-w-0">{item}</span></li>
        ))}
      </ul>
    </ProfileSection>
  )
}

function Steps() {
  return (
    <ProfileSection title="How it works">
      <ol className="space-y-3">
        {STEPS.map(([title, text], index) => (
          <li key={title} className="flex gap-3">
            <span aria-hidden="true" className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary">{index + 1}</span>
            <span className="min-w-0 text-sm"><span className="block font-semibold text-stone-900">{title}</span><span className="text-stone-600">{text}</span></span>
          </li>
        ))}
      </ol>
    </ProfileSection>
  )
}

// The application itself. Until the registration API exists it only says so: the button stays
// disabled and nothing is stored, submitted or simulated.
function TutorApplicationSlot() {
  return (
    <Card as="section" padding="compact" className="sm:p-5" aria-labelledby="tutor-application-title">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <h2 id="tutor-application-title" className="text-lg font-semibold text-stone-900">Tutor application</h2>
          <p id="tutor-application-note" className="mt-1 text-sm text-stone-600">Applications open soon. Nothing is sent from this page and your account stays as it is.</p>
        </div>
        <PillButton variant="solid" disabled aria-describedby="tutor-application-note" className="min-h-11 shrink-0 px-5">Apply to Become a Tutor</PillButton>
      </div>
    </Card>
  )
}

export function BecomeTutorPage() {
  const account = useAccountMode()
  const { profile } = useMyProfile()
  const initials = initialsOf(profile?.fullName) || account.user.initials
  return (
    <ProfilePageShell header={<AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={initials} />} back={<ProfileBackLink to={ROUTES.me}>Back to My Profile</ProfileBackLink>}>
      <Hero />
      <div className="grid gap-4 md:grid-cols-2">
        <Requirements />
        <Steps />
      </div>
      <TutorApplicationSlot />
    </ProfilePageShell>
  )
}
