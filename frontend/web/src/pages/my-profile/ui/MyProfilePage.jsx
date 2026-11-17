import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { useMockOnboarding, TUTOR_APPLICATION, ONBOARDING_STATUS, startMockTutorApplication } from '@/entities/onboarding'
import { isLoggedIn } from '@/entities/session'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { Avatar, Badge, Card, Dialog, GraduationCapIcon, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import logo from '@/shared/assets/logo.png'
import { TutorMyProfile } from './TutorMyProfile'

export function MyProfilePage() {
  const account = useAccountMode()
  const preview = useMockOnboarding()
  const navigate = useNavigate()
  const authenticated = isLoggedIn()
  const editable = !authenticated && preview?.status === ONBOARDING_STATUS.EMAIL_VERIFIED
  const user = account.user
  const [editing, setEditing] = useState(false)
  const [updated, setUpdated] = useState(false)
  const [security, setSecurity] = useState('')
  if (!authenticated && !preview) return <Navigate to={ROUTES.login} replace />
  if (!authenticated && !editable) return <Navigate to={ROUTES.verify} replace />
  if (account.mode === 'tutor') return <TutorMyProfile account={account} preview={preview} />
  const personal = editable ? preview.personalProfile : { fullName: user.name, phone: '', location: user.location, bio: user.headline }
  const application = account.application
  const applicationLabel = account.applicationLabel
  const learnerCompletion = editable && preview.learnerProfileCompleted ? 100 : 0
  const openTutorApplication = () => {
    if (editable && application === TUTOR_APPLICATION.NONE) startMockTutorApplication()
    navigate(ROUTES.becomeTutor)
  }
  return <>
    <AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={user.initials} />
    <main className="profile-presentation mx-auto grid max-w-4xl gap-4 px-4 py-6 sm:gap-5 sm:px-6 sm:py-10">
      <h1 className="text-3xl font-semibold tracking-tight text-stone-900">My Profile</h1>
      {editable ? <p className="text-sm text-neutral-600">Demo Mode — your saved details stay in this browser session and are not sent to a server.</p> : <p className="text-sm text-neutral-600">Demo Mode — sample profile. Explore Tutor Onboarding and save a local application draft without changing your account information or permissions.</p>}
      <Card>
        <div className="flex flex-wrap items-center gap-5">
          <Avatar initials={user.initials} size="profile" />
          <div className="min-w-0 flex-1"><h2 className="break-words text-2xl font-semibold">{user.name}</h2><p className="mt-1 break-all text-sm text-neutral-600">{user.email || 'Email not available in sample data'}</p>
            <div className="mt-3 flex flex-wrap gap-2">{user.roles.map(role => <Badge key={role}>{role.toUpperCase()}{account.source !== 'authenticated' ? ' (demo)' : ''}</Badge>)}<Badge>Active mode: {account.mode}</Badge>{application !== TUTOR_APPLICATION.NONE && <Badge>Application: {account.applicationStatus}{['preview', 'authenticated-demo'].includes(account.source) ? ' (demo)' : ''}</Badge>}<Badge>{editable ? 'Email verified (mock)' : 'Sample verification status'}</Badge></div>
          </div>
          {editable && !editing && <PillButton className="min-h-11 px-5" onClick={() => { setEditing(true); setUpdated(false) }}>Edit Profile</PillButton>}
        </div>
      </Card>
      <Card>
        <h2 className="text-xl font-semibold">Personal Information</h2>
        {editing ? <EditProfileForm initialValues={personal} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} /> : <dl className="mt-4 grid gap-4 sm:grid-cols-2">{[['Full name', personal.fullName], ['Phone number', personal.phone], ['Location', personal.location], ['About me', personal.bio]].map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-sm text-neutral-500">{label}</dt><dd className="mt-1 break-words text-sm">{value || 'Not added yet'}</dd></div>)}</dl>}
        {updated && <p role="status" className="mt-4 text-sm text-primary">Profile updated (mock).</p>}
      </Card>
      {account.mode === 'learner' && <Card>
        <h2 className="text-xl font-semibold">Learner Profile</h2>
        <div className="my-4 flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
          <p className="text-sm text-neutral-600">{editable && preview.learnerProfileCompleted ? 'Complete (mock). Find Tutors and Post Learning Request are available.' : 'Add your grade, location, subjects and learning goals when you are ready.'}</p>
          <span className="shrink-0 rounded-full bg-primary/10 px-3 py-1 text-xs font-semibold text-primary">{learnerCompletion}% complete</span>
        </div>
        {editable && preview.learnerProfile && <dl className="mb-4 grid gap-3 text-sm sm:grid-cols-2">{[['Grade', preview.learnerProfile.grade], ['Location', preview.learnerProfile.location], ['Subjects', preview.learnerProfile.interestedSubjects.join(', ')], ['Learning goal', preview.learnerProfile.learningGoal]].map(([label, value]) => <div key={label}><dt className="text-neutral-500">{label}</dt><dd className="break-words">{value || 'Not added yet'}</dd></div>)}</dl>}
        {editable && <Link to={`${ROUTES.learnerCompletion}?next=profile`} className="text-sm font-semibold text-primary underline">{preview.learnerProfileCompleted ? 'Edit Learner Profile' : 'Complete Learner Profile'}</Link>}
      </Card>}
      <Card>
        <h2 className="text-xl font-semibold">Account &amp; Security</h2>
        <p className="my-3 text-sm text-neutral-600">{editable ? 'Email verified (mock)' : 'Sample verification status — no account changes.'}</p>
        <div className="flex flex-wrap gap-3"><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div>
      </Card>
      {account.applicationLabel && <Card>
        <div className="flex items-start gap-3">
          <GraduationCapIcon size="button" className="mt-0.5 h-6 w-6 shrink-0 text-primary" />
          <div className="min-w-0 flex-1">
            <h2 className="text-xl font-semibold">{applicationLabel}</h2>
            <p className="my-3 text-sm leading-relaxed text-neutral-600">Share your knowledge, connect with learners, and start your teaching journey on TutorNET.</p>
            <><p className="mb-4 text-sm text-primary">Application: {account.applicationStatus}{['preview', 'authenticated-demo'].includes(account.source) ? ' (demo)' : ''}</p><button type="button" onClick={openTutorApplication} className="inline-flex min-h-11 items-center rounded-full border border-primary px-5 py-2 text-sm font-semibold text-primary hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-primary">{applicationLabel}</button></>
          </div>
        </div>
      </Card>}
      <Link to={ROUTES.home} className="text-sm text-primary underline">Back to Dashboard</Link>
    </main>
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm"><p className="text-sm leading-relaxed text-neutral-600">{security === 'Change Password' ? 'Password changes require backend support. No password has been changed.' : 'Account settings are a UI preview. No account settings have been changed.'}</p><PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton></Dialog>
  </>
}
