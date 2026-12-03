import { useProfileWorkspaceState } from '@/features/edit-profile/model/useProfileWorkspaceState'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { AccountSettings, ChangePasswordForm } from '@/features/account-security'
import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { RemovePhotoButton } from '@/features/edit-profile/ui/RemovePhotoButton'
import { ChangeAvatar } from '@/features/edit-profile/ui/ChangeAvatar'
import { EducationSection } from '@/features/edit-education'
import { LearnerCompletionDetails, ProfileStatus, formatLocation, getLearnerCompletion, initialsOf, toPersonalValues, useAvatarImage, useCurrentAccount, useMyProfile } from '@/entities/profile'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { Avatar, Badge, Dialog, GraduationCapIcon, PencilIcon, ProfileButton } from '@/shared/ui'
import { ProfileAccountMenu, ProfileFacts, ProfileHero, ProfilePageShell, ProfileRoleBadges, ProfileSection } from '@/widgets/profile-page'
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
  const { editing, setEditing, security, setSecurity } = useProfileWorkspaceState()
  const [updated, setUpdated] = useState(false)
  if (!authenticated) return <Navigate to={ROUTES.login} replace />
  if (account.mode === 'tutor') return <TutorMyProfile account={account} />
  const personal = { ...toPersonalValues(profile), location: formatLocation(profile?.location) }
  const completion = getLearnerCompletion(profile)
  const applicationLabel = account.applicationLabel
  const openTutorApplication = () => navigate(ROUTES.becomeTutor)
  const header = <AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={user.initials} />
  // Tutor registration has no API yet (BE-012): this only leads to the Become a Tutor page.
  const becomeTutor = account.applicationLabel && (
    <ProfileSection title={applicationLabel}>
      <p className="text-sm leading-relaxed text-stone-600">Share your knowledge and teach learners on TutorNET, with the account you already use.</p>
      <button type="button" onClick={openTutorApplication} className="mt-3 inline-flex min-h-10 items-center gap-2 rounded-lg bg-primary px-4 text-sm font-semibold text-white hover:bg-primary-dark focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><GraduationCapIcon className="h-4 w-4" />{applicationLabel}</button>
    </ProfileSection>
  )
  return <>
    <ProfilePageShell header={header}>
      <ProfileHero
        avatar={profile ? <ChangeAvatar initials={user.initials} name={profile.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} onMessage={setPhotoMessage} /> : <Avatar initials={user.initials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
        name={user.name}
        meta={<span className="break-all">{emailText}</span>}
        badges={<ProfileRoleBadges roles={user.roles}>{account.source !== 'authenticated' && <Badge>Demo</Badge>}</ProfileRoleBadges>}
        actions={<>
          {editable && !editing && <ProfileButton className="inline-flex items-center gap-2" onClick={() => { setEditing(true); setUpdated(false) }}><PencilIcon size="small" />Edit Profile</ProfileButton>}
          {editable && !editing && profile.avatarUrl && <RemovePhotoButton onRemoved={() => setPhotoMessage({ ok: true, text: 'Photo removed.' })} onError={text => setPhotoMessage({ ok: false, text })} />}
          <ProfileAccountMenu onSelect={setSecurity} />
        </>}
      >
        {profile?.learner && <p className="mt-4 border-t border-stone-200 pt-3 text-sm text-stone-600">Public profile: <span className="font-medium text-stone-800">{profile.learner.visibility === 'PUBLIC' ? 'Visible' : profile.learner.visibility === 'HIDDEN' ? 'Hidden' : 'Unavailable'}</span></p>}
        {photoMessage && <p role={photoMessage.ok ? 'status' : 'alert'} className={`mt-3 text-sm ${photoMessage.ok ? 'text-primary' : 'text-red-600'}`}>{photoMessage.text}</p>}
      </ProfileHero>
      <ProfileStatus query={query} />
      <ProfileSection title="Personal Information">
        {editing && profile
          ? <EditProfileForm initialValues={toPersonalValues(profile)} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} />
          : <ProfileFacts fields={[{ label: 'Full name', value: personal.fullName }, { label: 'Location', value: personal.location }, { label: 'About me', value: personal.bio, wide: true }]} />}
        {updated && <p role="status" className="mt-3 text-sm text-primary">Profile updated.</p>}
      </ProfileSection>
      {account.mode === 'learner' && <ProfileSection title="Learner Profile" action={<span className="shrink-0 rounded-lg bg-primary/10 px-3 py-1 text-xs font-semibold text-primary">{completion.summary}</span>}>
        <p className="text-sm text-stone-600">{completion.status}{completion.complete ? '. Find Tutors and Post Learning Request are available.' : ''}</p>
        {editable && <LearnerCompletionDetails completion={completion} className="mt-3" />}
        {editable && profile.learner && <div className="mt-4"><ProfileFacts fields={[{ label: 'Grade', value: profile.learner.currentGrade }, { label: 'Location', value: personal.location }]} /></div>}
        {editable && <Link to={`${ROUTES.learnerCompletion}?next=profile`} className="mt-4 inline-flex text-sm font-semibold text-primary underline-offset-4 hover:underline">{completion.complete ? 'Edit Learner Profile' : 'Complete Learner Profile'}</Link>}
      </ProfileSection>}
      {account.mode === 'learner' && editable && <EducationSection />}
      {becomeTutor}
    </ProfilePageShell>
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm">
      {security === 'Change Password' ? <ChangePasswordForm onCancel={() => setSecurity('')} /> : security ? <AccountSettings /> : null}
      {security && security !== 'Change Password' && <ProfileButton className="mt-5" onClick={() => setSecurity('')}>Close</ProfileButton>}
    </Dialog>
  </>
}
