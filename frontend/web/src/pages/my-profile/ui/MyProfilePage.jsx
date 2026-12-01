import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { AccountSettings, ChangePasswordForm } from '@/features/account-security'
import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { TUTOR_APPLICATION } from '@/entities/onboarding'
import { EditProfileForm, UNSUPPORTED_FIELD_HINT } from '@/features/edit-profile/ui/EditProfileForm'
import { RemovePhotoButton } from '@/features/edit-profile/ui/RemovePhotoButton'
import { ChangeAvatar } from '@/features/edit-profile/ui/ChangeAvatar'
import { EducationSection } from '@/features/edit-education'
import { LearnerCompletionDetails, ProfileStatus, formatLocation, getLearnerCompletion, initialsOf, toPersonalValues, useAvatarImage, useCurrentAccount, useMyProfile } from '@/entities/profile'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { Avatar, Badge, Card, Dialog, GraduationCapIcon, PencilIcon, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { isLoggedIn } from '@/entities/session'
import logo from '@/shared/assets/logo.png'
import { TutorMyProfile } from './TutorMyProfile'

export function MyProfilePage() {
  const account = useAccountMode()
  const navigate = useNavigate()
  const authenticated = isLoggedIn()
  // Personal and learner details come from the Profile Service (GET/PATCH /profiles/me).
  const query = useMyProfile()
  const profile = query.profile
  const avatar = useAvatarImage(profile)
  // Email comes from Identity (GET /api/v1/users/me); shown only for the current session's user.
  const identity = useCurrentAccount()
  const email = identity.data?.userId && identity.data.userId === query.userId ? identity.data.email : null
  const emailText = email || (identity.isPending ? 'Loading email…' : identity.isError ? 'Email unavailable right now' : '')
  const [photoMessage, setPhotoMessage] = useState(null)
  const editable = Boolean(profile)
  const name = profile?.fullName?.trim() || account.user.name
  const user = { ...account.user, name, initials: initialsOf(profile?.fullName) || account.user.initials }
  const [editing, setEditing] = useState(false)
  const [updated, setUpdated] = useState(false)
  const [security, setSecurity] = useState('')
  if (!authenticated) return <Navigate to={ROUTES.login} replace />
  if (account.mode === 'tutor') return <TutorMyProfile account={account} />
  const personal = { ...toPersonalValues(profile), location: formatLocation(profile?.location) }
  const completion = getLearnerCompletion(profile)
  const application = account.application
  const applicationLabel = account.applicationLabel
  // Tutor applications stay local and unsupported (BE-012); Become a Tutor starts nothing here.
  const openTutorApplication = () => navigate(ROUTES.becomeTutor)
  return <>
    <AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={user.initials} />
    <main className="profile-presentation mx-auto grid max-w-4xl gap-4 px-4 py-6 sm:gap-5 sm:px-6 sm:py-10">
      <h1 className="text-3xl font-semibold tracking-tight text-stone-900">My Profile</h1>
      <ProfileStatus query={query} />
      <Card>
        <div className="flex flex-wrap items-center gap-5">
          {profile ? <ChangeAvatar initials={user.initials} name={profile.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} onMessage={setPhotoMessage} /> : <Avatar initials={user.initials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
          <div className="min-w-0 flex-1"><h2 className="break-words text-2xl font-semibold">{user.name}</h2><p className="mt-1 break-all text-sm text-neutral-600">{emailText}</p>
            <div className="mt-3 flex flex-wrap gap-2">{user.roles.map(role => <Badge key={role}>{role.toUpperCase()}{account.source !== 'authenticated' ? ' (demo)' : ''}</Badge>)}<Badge>Active mode: {account.mode}</Badge>{application !== TUTOR_APPLICATION.NONE && <Badge>Application: {account.applicationStatus}{account.localApplication ? ' (demo)' : ''}</Badge>}</div>
          </div>
          {editable && !editing && <div className="flex flex-wrap gap-3">
            <PillButton className="inline-flex min-h-11 items-center gap-2 px-5" onClick={() => { setEditing(true); setUpdated(false) }}><PencilIcon size="small" />Edit Profile</PillButton>
            {profile.avatarUrl && <RemovePhotoButton onRemoved={() => setPhotoMessage({ ok: true, text: 'Photo removed.' })} onError={text => setPhotoMessage({ ok: false, text })} />}
          </div>}
        </div>
        {photoMessage && <p role={photoMessage.ok ? 'status' : 'alert'} className={`mt-4 text-sm ${photoMessage.ok ? 'text-primary' : 'text-red-600'}`}>{photoMessage.text}</p>}
      </Card>
      <Card>
        <h2 className="text-xl font-semibold">Personal Information</h2>
        {editing && profile ? <EditProfileForm initialValues={toPersonalValues(profile)} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} /> : <dl className="mt-4 grid gap-4 sm:grid-cols-2">{[['Full name', personal.fullName], ['Phone number', UNSUPPORTED_FIELD_HINT], ['Location', personal.location], ['About me', personal.bio]].map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-sm text-neutral-500">{label}</dt><dd className="mt-1 break-words text-sm">{value || 'Not added yet'}</dd></div>)}</dl>}
        {updated && <p role="status" className="mt-4 text-sm text-primary">Profile updated.</p>}
      </Card>
      {account.mode === 'learner' && <Card>
        <h2 className="text-xl font-semibold">Learner Profile</h2>
        <div className="my-4 flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
          <p className="text-sm text-neutral-600">{completion.status}{completion.complete ? '. Find Tutors and Post Learning Request are available.' : ''}</p>
          <span className="shrink-0 rounded-full bg-primary/10 px-3 py-1 text-xs font-semibold text-primary">{completion.summary}</span>
        </div>
        {editable && <LearnerCompletionDetails completion={completion} className="mb-4" />}
        {editable && profile.learner && <dl className="mb-4 grid gap-3 text-sm sm:grid-cols-2">{[['Grade', profile.learner.currentGrade], ['Location', personal.location], ['Subjects', UNSUPPORTED_FIELD_HINT], ['Learning goal', UNSUPPORTED_FIELD_HINT]].map(([label, value]) => <div key={label}><dt className="text-neutral-500">{label}</dt><dd className="break-words">{value || 'Not added yet'}</dd></div>)}</dl>}
        {editable && <Link to={`${ROUTES.learnerCompletion}?next=profile`} className="text-sm font-semibold text-primary underline">{completion.complete ? 'Edit Learner Profile' : 'Complete Learner Profile'}</Link>}
      </Card>}
      {account.mode === 'learner' && editable && <EducationSection />}
      <Card>
        <h2 className="text-xl font-semibold">Account &amp; Security</h2>
        <p className="my-3 text-sm text-neutral-600">Change your password or review where your account is signed in.</p>
        <div className="flex flex-wrap gap-3"><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton className="min-h-11 px-5" onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div>
      </Card>
      {account.applicationLabel && <Card>
        <div className="flex items-start gap-3">
          <GraduationCapIcon size="button" className="mt-0.5 h-6 w-6 shrink-0 text-primary" />
          <div className="min-w-0 flex-1">
            <h2 className="text-xl font-semibold">{applicationLabel}</h2>
            <p className="my-3 text-sm leading-relaxed text-neutral-600">Share your knowledge, connect with learners, and start your teaching journey on TutorNET.</p>
            <><p className="mb-4 text-sm text-primary">Application: {account.applicationStatus}{account.localApplication ? ' (demo)' : ''}</p><button type="button" onClick={openTutorApplication} className="inline-flex min-h-11 items-center rounded-full border border-primary px-5 py-2 text-sm font-semibold text-primary hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-primary">{applicationLabel}</button></>
          </div>
        </div>
      </Card>}
      <Link to={ROUTES.home} className="text-sm text-primary underline">Back to Dashboard</Link>
    </main>
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm">
      {security === 'Change Password' ? <ChangePasswordForm onCancel={() => setSecurity('')} /> : security ? <AccountSettings /> : null}
      {security && security !== 'Change Password' && <PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton>}
    </Dialog>
  </>
}
