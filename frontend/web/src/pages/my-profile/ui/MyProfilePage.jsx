import { useAccountMode } from '@/features/account-mode/model/accountMode'
import React, { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { useMockOnboarding, TUTOR_APPLICATION, ONBOARDING_STATUS, startMockTutorApplication } from '@/entities/onboarding'
import { getCurrentIdentity, isLoggedIn } from '@/entities/session'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { getMyProfile, updateMyProfile } from '@/entities/profile'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { Avatar, Badge, Card, Dialog, GraduationCapIcon, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import logo from '@/shared/assets/logo.png'

export function MyProfilePage() {
  const account = useAccountMode()
  const preview = useMockOnboarding()
  const navigate = useNavigate()
  const authenticated = isLoggedIn()
  const queryClient = useQueryClient()
  const identityQuery = useQuery({ queryKey: ['identity', 'me'], queryFn: getCurrentIdentity, enabled: authenticated })
  const profileQuery = useQuery({ queryKey: ['profile', 'me'], queryFn: getMyProfile, enabled: authenticated })
  const demoEditable = !authenticated && preview?.status === ONBOARDING_STATUS.EMAIL_VERIFIED
  const authenticatedLoading = authenticated && (identityQuery.isLoading || profileQuery.isLoading)
  const authenticatedError = authenticated && (identityQuery.isError || profileQuery.isError)
  const editable = authenticated ? !authenticatedLoading && !authenticatedError : demoEditable
  const identity = identityQuery.data
  const backendProfile = profileQuery.data
  const backendName = typeof backendProfile?.fullName === 'string' ? backendProfile.fullName.trim() : ''
  const backendEmail = typeof identity?.email === 'string' ? identity.email.trim() : ''
  const displayName = backendName || backendEmail || 'Name unavailable'
  const user = authenticated
    ? { id: identity?.userId || backendProfile?.userId || 'authenticated-user', name: displayName, initials: getInitials(displayName), email: backendEmail, roles: Array.isArray(identity?.roles) ? identity.roles : [] }
    : account.user
  const [editing, setEditing] = useState(false)
  const [updated, setUpdated] = useState(false)
  const [security, setSecurity] = useState('')
  if (!authenticated && !preview) return <Navigate to={ROUTES.login} replace />
  if (!authenticated && !editable) return <Navigate to={ROUTES.verify} replace />
  if (authenticated && authenticatedLoading) return <ProfileState message="Loading your profile…" role="status" />
  if (authenticated && authenticatedError) return <ProfileState message="Could not load your identity or profile." onRetry={() => Promise.all([identityQuery.refetch(), profileQuery.refetch()])} />
  const personal = authenticated
    ? { fullName: backendProfile?.fullName ?? '', phone: '', location: [backendProfile?.location?.district, backendProfile?.location?.province].filter(Boolean).join(', '), bio: backendProfile?.bio ?? '' }
    : editable ? preview.personalProfile : { fullName: user.name, phone: '', location: user.location, bio: user.headline }
  const saveProfile = async values => {
    const updatedProfile = await updateMyProfile({ fullName: values.fullName.trim(), bio: values.bio.trim() || null })
    queryClient.setQueryData(['profile', 'me'], updatedProfile)
    return true
  }
  const application = authenticated ? TUTOR_APPLICATION.NONE : account.application
  const applicationLabel = authenticated ? null : account.applicationLabel
  const learnerCompletion = !authenticated && editable && preview?.learnerProfileCompleted ? 100 : 0
  const source = authenticated ? 'authenticated' : account.source
  const openTutorApplication = () => {
    if (editable && application === TUTOR_APPLICATION.NONE) startMockTutorApplication()
    navigate(ROUTES.becomeTutor)
  }
  return <React.Fragment>
      <AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={user.initials} />
    <main className="profile-presentation mx-auto grid max-w-4xl gap-4 px-4 py-6 sm:gap-5 sm:px-6 sm:py-10">
      <h1 className="text-3xl font-semibold tracking-tight text-stone-900">My Profile</h1>
      {authenticated ? <p className="text-sm text-neutral-600">Saved to your TutorNET profile.</p> : editable ? <p className="text-sm text-neutral-600">Demo Mode — your saved details stay in this browser session and are not sent to a server.</p> : <p className="text-sm text-neutral-600">Demo Mode — sample profile. Explore Tutor Onboarding and save a local application draft without changing your account information or permissions.</p>}
      <Card>
        <div className="flex flex-wrap items-center gap-5">
          <Avatar initials={user.initials} size="profile" />
          <div className="min-w-0 flex-1"><h2 className="break-words text-2xl font-semibold">{user.name}</h2><p className="mt-1 break-all text-sm text-neutral-600">{user.email || (authenticated ? 'Email unavailable' : 'Email not available in sample data')}</p>
            <div className="mt-3 flex flex-wrap gap-2">{user.roles.map(role => <Badge key={role}>{role.toUpperCase()}{source !== 'authenticated' ? ' (demo)' : ''}</Badge>)}{application !== TUTOR_APPLICATION.NONE && <Badge>Application: {account.applicationStatus}{['preview', 'authenticated-demo'].includes(source) ? ' (demo)' : ''}</Badge>}{!authenticated && <Badge>{editable ? 'Email verified (mock)' : 'Sample verification status'}</Badge>}</div>
          </div>
          {editable && !editing && <PillButton className="min-h-11 px-5" onClick={() => { setEditing(true); setUpdated(false) }}>Edit Profile</PillButton>}
        </div>
      </Card>
      <Card>
        <h2 className="text-xl font-semibold">Personal Information</h2>
        {editing ? <EditProfileForm initialValues={personal} backendFields={authenticated} saveProfile={authenticated ? saveProfile : undefined} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} /> : <dl className="mt-4 grid gap-4 sm:grid-cols-2">{[['Full name', personal.fullName], ...(!authenticated ? [['Phone number', personal.phone]] : []), ['Location', personal.location], ['About me', personal.bio]].map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-sm text-neutral-500">{label}</dt><dd className="mt-1 break-words text-sm">{value || 'Not added yet'}</dd></div>)}</dl>}
        {updated && <p role="status" className="mt-4 text-sm text-primary">{authenticated ? 'Profile updated.' : 'Profile updated (mock).'}</p>}
      </Card>
      <Card>
        <h2 className="text-xl font-semibold">Learner Profile</h2>
        <div className="my-4 flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
          <p className="text-sm text-neutral-600">{authenticated ? (backendProfile?.learner ? `Learner profile: ${backendProfile.learner.currentGrade || 'Grade unavailable'}` : 'Learner profile data unavailable.') : editable && preview?.learnerProfileCompleted ? 'Complete (mock). Find Tutors and Post Learning Request are available.' : 'Add your grade, location, subjects and learning goals when you are ready.'}</p>
          <span className="shrink-0 rounded-full bg-primary/10 px-3 py-1 text-xs font-semibold text-primary">{learnerCompletion}% complete</span>
        </div>
        {!authenticated && editable && preview?.learnerProfile && <dl className="mb-4 grid gap-3 text-sm sm:grid-cols-2">{[['Grade', preview.learnerProfile.grade], ['Location', preview.learnerProfile.location], ['Subjects', preview.learnerProfile.interestedSubjects.join(', ')], ['Learning goal', preview.learnerProfile.learningGoal]].map(([label, value]) => <div key={label}><dt className="text-neutral-500">{label}</dt><dd className="break-words">{value || 'Not added yet'}</dd></div>)}</dl>}
        {!authenticated && editable && <Link to={`${ROUTES.learnerCompletion}?next=profile`} className="text-sm font-semibold text-primary underline">{preview?.learnerProfileCompleted ? 'Edit Learner Profile' : 'Complete Learner Profile'}</Link>}
      </Card>
      <Card>
        <h2 className="text-xl font-semibold">Account &amp; Security</h2>
        <p className="my-3 text-sm text-neutral-600">{authenticated ? 'Email verification status unavailable' : editable ? 'Email verified (mock)' : 'Sample verification status — no account changes.'}</p>
        <div className="flex flex-wrap gap-3"><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div>
      </Card>
      {!authenticated && account.applicationLabel && <Card>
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
  </React.Fragment>
}

function getInitials(value) {
  return value.split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() || '?'
}

function ProfileState({ message, role = 'alert', onRetry }) {
  return <main className="mx-auto max-w-4xl px-4 py-10"><p role={role} className="text-sm text-neutral-600">{message}</p>{onRetry && <button type="button" className="mt-4 text-sm font-semibold text-primary underline" onClick={() => { void onRetry().catch(() => {}) }}>Retry</button>}</main>
}
