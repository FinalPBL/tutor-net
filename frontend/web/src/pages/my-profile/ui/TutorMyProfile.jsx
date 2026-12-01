import { useState } from 'react'
import { Link } from 'react-router-dom'
import { AccountSettings, ChangePasswordForm } from '@/features/account-security'
import { LearningRelationshipsCard, useMyOffers } from '@/entities/opportunity'
import { ProfileStatus, formatLocation, initialsOf, toPersonalValues, useAvatarImage, useCurrentAccount, useMyProfile } from '@/entities/profile'
import { EditProfileForm, UNSUPPORTED_FIELD_HINT } from '@/features/edit-profile/ui/EditProfileForm'
import { RemovePhotoButton } from '@/features/edit-profile/ui/RemovePhotoButton'
import { ChangeAvatar } from '@/features/edit-profile/ui/ChangeAvatar'
import { EducationSection } from '@/features/edit-education'
import { CertificatesSection, ExperienceSection, RatesSection, TeachingCapabilitySection, TeachingDetailsSection, VerificationCard } from '@/features/edit-tutor-profile'
import { ROUTES } from '@/shared/config'
import { Avatar, Badge, Card, Dialog, PillButton } from '@/shared/ui'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logo from '@/shared/assets/logo.png'
import './tutorMyProfile.css'

function ProfileSection({ title, action, children }) {
  return <Card padding="compact"><div className="flex flex-wrap items-center justify-between gap-2"><h2 className="text-base font-semibold text-stone-900">{title}</h2>{action}</div><div className="mt-3">{children}</div></Card>
}

function ProfileFields({ fields }) {
  return <dl className="grid gap-x-4 gap-y-3 text-sm sm:grid-cols-2">{fields.map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-xs text-stone-500">{label}</dt><dd className="mt-1 whitespace-pre-wrap break-words text-stone-800">{value === 0 ? 0 : value || 'Not added yet'}</dd></div>)}</dl>
}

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
  const offers = useMyOffers()
  const email = identity.data?.userId && identity.data.userId === query.userId ? identity.data.email : null
  const [editing, setEditing] = useState(false)
  const [message, setMessage] = useState(null)
  const [security, setSecurity] = useState('')
  const name = profile?.fullName?.trim() || account.user.name
  const displayUser = { ...account.user, name, initials: initialsOf(profile?.fullName) || account.user.initials }
  const personal = profile ? toPersonalValues(profile) : null

  return <div className="tutor-my-profile"><HomeLayout
    header={<AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={displayUser.initials} />}
    left={<ProfileSidebar user={displayUser} applications={offers.data ?? []} />}
    center={<div className="space-y-4">
      <Card padding="compact">
        <div className="flex flex-wrap items-center gap-3">
          {profile ? <ChangeAvatar initials={displayUser.initials} name={profile.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} onMessage={setMessage} /> : <Avatar initials={displayUser.initials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
          <div className="min-w-0 flex-1"><h1 className="text-lg font-semibold text-stone-900">My Profile</h1><p className="break-words font-medium">{displayUser.name}</p><p className="mt-1 break-all text-sm text-stone-500">{email || (identity.isPending ? 'Loading email…' : '')}</p></div>
          <div className="flex flex-wrap gap-2">{account.user.roles.map(role => <Badge key={role}>{role.toUpperCase()}</Badge>)}<Badge>Active mode: Tutor</Badge></div>
          {profile && !editing && <div className="flex flex-wrap gap-2">
            <PillButton onClick={() => { setEditing(true); setMessage(null) }}>Edit Profile</PillButton>
            {profile.avatarUrl && <RemovePhotoButton onRemoved={() => setMessage({ ok: true, text: 'Photo removed.' })} onError={text => setMessage({ ok: false, text })} />}
          </div>}
          {tutor && <Link to={ROUTES.publicTutor(profile.userId)} className="text-sm font-semibold text-primary underline">View public profile</Link>}
        </div>
        {message && <p role={message.ok ? 'status' : 'alert'} className={`mt-3 text-sm ${message.ok ? 'text-primary' : 'text-red-600'}`}>{message.text}</p>}
      </Card>
      <ProfileStatus query={query} />
      {profile && <>
        <ProfileSection title="Personal information">
          {editing ? <EditProfileForm initialValues={personal} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setMessage({ ok: true, text: 'Profile updated.' }) }} /> : <>
            <ProfileFields fields={[['Full name', personal.fullName], ['Email', email], ['Phone number', UNSUPPORTED_FIELD_HINT], ['Location', formatLocation(profile.location)]]} />
            <h3 className="mt-3 text-xs text-stone-500">About me</h3><p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{personal.bio || 'Not added yet'}</p>
          </>}
        </ProfileSection>
        <TeachingDetailsSection key={tutor ? 'tutor' : 'new'} tutor={tutor} />
        <TeachingCapabilitySection tutorUserId={profile.userId} />
        <RatesSection tutor={tutor} />
        <ExperienceSection tutor={tutor} />
        <CertificatesSection tutor={tutor} />
        <EducationSection />
      </>}
      <Link to={ROUTES.home} className="inline-block text-sm text-primary underline">Back to Dashboard</Link>
    </div>}
    right={<div className="space-y-4">
      {profile && <VerificationCard tutor={tutor} />}
      <LearningRelationshipsCard role="tutor" title="My learners" />
      <ProfileSection title="Account & Security"><div className="flex flex-wrap gap-2"><PillButton onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div></ProfileSection>
    </div>}
  />
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm">
      {security === 'Change Password' ? <ChangePasswordForm onCancel={() => setSecurity('')} /> : security ? <AccountSettings /> : null}
      {security && security !== 'Change Password' && <PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton>}
    </Dialog>
  </div>
}
