import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { initialsOf, useMyProfile } from '@/entities/profile'
import { ROUTES } from '@/shared/config'
import logo from '@/shared/assets/logo.png'
import { CheckIcon, GraduationCapIcon } from '@/shared/ui'
import { TutorApplication } from '@/features/tutor-application'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { ProfileBackLink, ProfilePageShell, ProfileSection } from '@/widgets/profile-page'

// Become a Tutor (signed-in): same App Shell and column as My Profile. The application is the
// Tutor extension of the profile (BE-012): draft → submit → admin decision; on approval Identity
// grants TUTOR and a session refresh adds Tutor mode without signing out.

const REQUIREMENTS = [
  'Your full name',
  'Years of teaching experience',
  'Teaching mode: online, offline or hybrid',
  'Optional: certificates (PDF, JPG or PNG, up to 10 MB)',
]

const STEPS = [
  ['Apply', 'Save a draft, add certificates if you have them, then submit for review.'],
  ['Review', 'An administrator approves or declines it. If declined, update it and resubmit.'],
  ['Switch to Tutor mode', 'Once approved, Tutor mode is added to this account. You keep Learner mode and stay signed in.'],
]

function Hero() {
  return (
    <section aria-labelledby="become-tutor-title" className="rounded-xl bg-primary p-6 text-white sm:p-8">
      <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-white/15"><GraduationCapIcon className="h-6 w-6" /></span>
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

export function BecomeTutorPage() {
  const account = useAccountMode()
  const query = useMyProfile({ watchTutorApplication: true })
  const { profile } = query
  const initials = initialsOf(profile?.fullName) || account.user.initials
  return (
    <ProfilePageShell header={<AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={initials} />} back={<ProfileBackLink to={ROUTES.me}>Back to My Profile</ProfileBackLink>}>
      <Hero />
      <div className="grid gap-4 md:grid-cols-2">
        <Requirements />
        <Steps />
      </div>
      <TutorApplication query={query} />
    </ProfilePageShell>
  )
}
