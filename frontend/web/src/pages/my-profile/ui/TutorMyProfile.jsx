import { useState } from 'react'
import { Link } from 'react-router-dom'
import { AccountSettings, ChangePasswordForm } from '@/features/account-security'
import { LearningRelationshipsCard } from '@/entities/opportunity'
import { ProfileStatus, formatLocation, initialsOf, toPersonalValues, useAvatarImage, useCurrentAccount, useMyProfile } from '@/entities/profile'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { RemovePhotoButton } from '@/features/edit-profile/ui/RemovePhotoButton'
import { ChangeAvatar } from '@/features/edit-profile/ui/ChangeAvatar'
import { EducationSection } from '@/features/edit-education'
import { CertificatesSection, ExperienceSection, RatesSection, TeachingCapabilitySection, TeachingDetailsSection, VerificationCard } from '@/features/edit-tutor-profile'
import { ROUTES } from '@/shared/config'
import { Avatar, Badge, Dialog, PillButton } from '@/shared/ui'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { ProfileFacts, ProfileHero, ProfilePageShell, ProfileSection } from '@/widgets/profile-page'
import logo from '@/shared/assets/logo.png'

// Tutor mode of My Profile, for an account whose Identity token carries the TUTOR role. Every value
// comes from the Profile Service (GET /profiles/me, tutor section) and the Skill Service (teaching
// pairs); nothing is stored locally. Headline, achievements and availability have no field in the
// contract (BE-013) and are not offered.
export function TutorMyProfile({ account }) {
  const query = useMyProfile()
  const profile = query.profile
  const tutor = profile?.tutor ?? null
  const avatar = useAvatarImage(profile)
  const identity = useCurrentAccount()
  const email = identity.data?.userId && identity.data.userId === query.userId ? identity.data.email : null
  const [editing, setEditing] = useState(false)
  const [message, setMessage] = useState(null)
  const [security, setSecurity] = useState('')
  const name = profile?.fullName?.trim() || account.user.name
  const displayUser = { ...account.user, name, initials: initialsOf(profile?.fullName) || account.user.initials }
  const personal = profile ? toPersonalValues(profile) : null

  const header = <AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={displayUser.initials} />
  const aside = <>
    {profile && <VerificationCard tutor={tutor} />}
    <LearningRelationshipsCard role="tutor" title="My learners" />
    <ProfileSection title="Account & Security">
      <div className="flex flex-wrap gap-2"><PillButton onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div>
    </ProfileSection>
  </>
  return <>
    <ProfilePageShell header={header} aside={aside}>
      <ProfileHero
        avatar={profile ? <ChangeAvatar initials={displayUser.initials} name={profile.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} onMessage={setMessage} /> : <Avatar initials={displayUser.initials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
        name={displayUser.name}
        meta={<span className="break-all">{email || (identity.isPending ? 'Loading email…' : '')}</span>}
        badges={account.user.roles.map(role => <Badge key={role}>{role.toUpperCase()}</Badge>)}
        actions={profile && <>
          {tutor && <Link to={ROUTES.publicTutor(profile.userId)} className="inline-flex items-center rounded-full border border-primary px-3 py-1 text-sm font-semibold text-primary hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">View public profile</Link>}
          {!editing && <PillButton onClick={() => { setEditing(true); setMessage(null) }}>Edit Profile</PillButton>}
          {!editing && profile.avatarUrl && <RemovePhotoButton onRemoved={() => setMessage({ ok: true, text: 'Photo removed.' })} onError={text => setMessage({ ok: false, text })} />}
        </>}
      >
        {message && <p role={message.ok ? 'status' : 'alert'} className={`mt-3 text-sm ${message.ok ? 'text-primary' : 'text-red-600'}`}>{message.text}</p>}
      </ProfileHero>
      <ProfileStatus query={query} />
      {profile && <>
        <ProfileSection title="Personal information">
          {editing
            ? <EditProfileForm initialValues={personal} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setMessage({ ok: true, text: 'Profile updated.' }) }} />
            : <ProfileFacts fields={[{ label: 'Full name', value: personal.fullName }, { label: 'Email', value: email }, { label: 'Location', value: formatLocation(profile.location) }, { label: 'About me', value: personal.bio, wide: true }]} />}
        </ProfileSection>
        <TeachingDetailsSection key={tutor ? 'tutor' : 'new'} tutor={tutor} />
        <TeachingCapabilitySection tutorUserId={profile.userId} />
        <RatesSection tutor={tutor} />
        <ExperienceSection tutor={tutor} />
        <CertificatesSection tutor={tutor} />
        <EducationSection />
      </>}
    </ProfilePageShell>
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm">
      {security === 'Change Password' ? <ChangePasswordForm onCancel={() => setSecurity('')} /> : security ? <AccountSettings /> : null}
      {security && security !== 'Change Password' && <PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton>}
    </Dialog>
  </>
}
