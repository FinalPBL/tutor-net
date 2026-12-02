import { useState } from 'react'
import { Link } from 'react-router-dom'
import { getApplications, useOffers } from '@/entities/opportunity'
import { avatarFileError, formatLocation, toPersonalValues, useAvatarImage, useMyProfile, useUploadAvatar } from '@/entities/profile'
import { socialApiEnabled } from '@/features/feed/model/useSocialHomeFeed'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { GRADES, SUBJECTS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { formatPreferredTimes, formatPriceRange, formatTeachingMode } from '@/shared/utils'
import { Avatar, Badge, Card, Dialog, PillButton } from '@/shared/ui'
import { LOCATIONS } from '@/features/tutor-profile-setup/model/constants'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logo from '@/shared/assets/logo.png'
import './tutorMyProfile.css'

const labels = (values, options) => values?.map(value => options.find(option => option.id === value)?.name ?? value).join(', ')

function ProfileSection({ title, children }) {
  return <Card padding="compact"><h2 className="text-base font-semibold text-stone-900">{title}</h2><div className="mt-3">{children}</div></Card>
}

function ProfileFields({ fields }) {
  return <dl className="grid gap-x-4 gap-y-3 text-sm sm:grid-cols-2">{fields.map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-xs text-stone-500">{label}</dt><dd className="mt-1 whitespace-pre-wrap break-words text-stone-800">{value === 0 ? 0 : value || 'Not added yet'}</dd></div>)}</dl>
}

export function TutorMyProfile({ account, preview }) {
  const user = account.user
  const draft = preview?.tutorDraft ?? {}
  const query = useMyProfile()
  const profile = socialApiEnabled && account.source === 'authenticated' ? query.profile : null
  const avatar = useAvatarImage(profile)
  const uploadAvatar = useUploadAvatar()
  const [photoError, setPhotoError] = useState('')
  const personal = profile ? { ...toPersonalValues(profile), location: formatLocation(profile.location) }
    : preview?.personalProfile ?? { fullName: user.name, phone: '', location: user.location, bio: user.bio ?? '' }
  const canEdit = Boolean(profile)
  async function changePhoto(event) {
    const file = event.target.files[0]
    event.target.value = ''
    if (!file) return
    const error = await avatarFileError(file)
    setPhotoError(error || '')
    if (!error) uploadAvatar.mutate(file, { onError: () => setPhotoError('Could not upload your profile photo.') })
  }
  const applications = useOffers(getApplications())
  const [editing, setEditing] = useState(false)
  const [updated, setUpdated] = useState(false)
  const [security, setSecurity] = useState('')
  const displayUser = { ...user, name: personal.fullName || user.name, initials: (personal.fullName || user.name).split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() }
  const subjects = labels(draft.subjects?.length ? draft.subjects : user.subjects, SUBJECTS)
  const grades = labels(draft.grades?.length ? draft.grades : user.grades, GRADES)
  const areas = labels(draft.teachingAreas?.length ? draft.teachingAreas : user.teachingAreas, LOCATIONS)
  const modes = draft.teachingMode ? formatTeachingMode(draft.teachingMode) : user.teachingModes?.map(formatTeachingMode).join(', ')
  const rate = user.listedRate ? formatPriceRange(user.listedRate, { compact: false }) : ''
  const availability = draft.availability || (user.preferredTimes?.length ? formatPreferredTimes(user.preferredTimes) : '')
  const experience = draft.experienceYears !== undefined && draft.experienceYears !== '' ? `${draft.experienceYears} years` : ''

  return <div className="tutor-my-profile"><HomeLayout
    header={<AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={displayUser.initials} />}
    left={<ProfileSidebar user={displayUser} applications={applications} />}
    center={<div className="space-y-4">
      <Card padding="compact">
        <div className="flex flex-wrap items-center gap-3">
          <Avatar initials={displayUser.initials} name={displayUser.name} size="profile" {...avatar} />
          <div className="min-w-0 flex-1"><h1 className="text-lg font-semibold text-stone-900">My Profile</h1><p className="break-words font-medium">{displayUser.name}</p><p className="mt-1 break-words text-sm text-stone-500">{draft.headline || user.headline}</p></div>
          <div className="flex flex-wrap gap-2">{user.roles.map(role => <Badge key={role}>{role.toUpperCase()}{account.source !== 'authenticated' ? ' (demo)' : ''}</Badge>)}<Badge>Active mode: Tutor</Badge></div>
          {canEdit && <label>Change profile photo <input type="file" accept="image/jpeg,image/png" disabled={uploadAvatar.isPending} onChange={changePhoto} /></label>}
          {photoError && <p role="alert">{photoError}</p>}
          {canEdit && !editing && <PillButton onClick={() => { setEditing(true); setUpdated(false) }}>Edit Profile</PillButton>}
        </div>
        {updated && <p role="status" className="mt-3 text-sm text-primary">Profile updated.</p>}
      </Card>
      <ProfileSection title="Personal information">
        {editing ? <EditProfileForm initialValues={personal} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} /> : <>
        <ProfileFields fields={[
          ['Full name', personal.fullName], ['Email', user.email || preview?.email],
          ['Phone number', personal.phone], ['Location', personal.location || user.location],
        ]} />
        <h3 className="mt-3 text-xs text-stone-500">About me</h3><p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{personal.bio || draft.bio || user.bio || 'Not added yet'}</p></>}
      </ProfileSection>
      <ProfileSection title="Professional profile">
        <ProfileFields fields={[
          ['Education', draft.education], ['Experience', experience],
          ['Certifications', draft.certifications], ['Achievements', draft.achievements],
        ]} />
      </ProfileSection>
      <ProfileSection title="Teaching capabilities">
        <ProfileFields fields={[[ 'Subjects', subjects ], [ 'Grades', grades ]]} />
        <p className="mt-3 text-sm text-stone-500">Skills are not available in the current profile.</p>
      </ProfileSection>
      <ProfileSection title="Teaching information">
        <ProfileFields fields={[
          ['Teaching areas', areas], ['Teaching mode', modes], ['Listed rate', rate],
          ...(draft.hourlyRate ? [['Expected hourly rate', `${Number(draft.hourlyRate).toLocaleString('en-US')} VND / hour`]] : []),
        ]} />
      </ProfileSection>
      <ProfileSection title="Tutor Availability"><p className="whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{availability || 'No availability added yet'}</p></ProfileSection>
      <Link to={ROUTES.home} className="inline-block text-sm text-primary underline">Back to Dashboard</Link>
    </div>}
    right={<div className="space-y-4">
      <ProfileSection title="Tutor application"><Badge>{account.applicationStatus}</Badge><Link to={ROUTES.becomeTutor} className="mt-3 block text-sm font-semibold text-primary underline">View application details</Link></ProfileSection>
      <ProfileSection title="Account & Security"><div className="flex flex-wrap gap-2"><PillButton onClick={() => setSecurity('Change Password')}>Change Password</PillButton><PillButton onClick={() => setSecurity('Account settings')}>Account settings</PillButton></div></ProfileSection>
    </div>}
  />
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm"><p className="text-sm leading-relaxed text-neutral-600">{security === 'Change Password' ? 'Password changes require backend support. No password has been changed.' : 'Account settings are a UI preview. No account settings have been changed.'}</p><PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton></Dialog>
  </div>
}
