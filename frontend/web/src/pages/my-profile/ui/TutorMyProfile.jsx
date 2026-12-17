import { useState } from 'react'
import { Link } from 'react-router-dom'
import { getApplications, useOffers } from '@/entities/opportunity'
import { formatLocation, toPersonalValues, useAvatarImage, useMyProfile } from '@/entities/profile'
import { useSessionUserId, useTutorToken } from '@/entities/profile/model/profileQueries'
import { EditProfileForm } from '@/features/edit-profile/ui/EditProfileForm'
import { GRADES, SUBJECTS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { formatPreferredTimes, formatPriceRange, formatTeachingMode } from '@/shared/utils'
import { Avatar, Badge, Card, Dialog, PillButton } from '@/shared/ui'
import { LOCATIONS } from '@/features/tutor-profile-setup/model/constants'
import { TutorCapabilityEditor } from '@/features/tutor-profile-setup/ui/TutorCapabilityEditor'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logo from '@/shared/assets/logo.png'
import './tutorMyProfile.css'

const labels = (values, options) => values?.map(value => options.find(option => option.id === value)?.name ?? value).join(', ')
const PROFILE_ACTOR_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

function ProfileSection({ title, children }) {
  return <Card padding="compact"><h2 className="text-base font-semibold text-stone-900">{title}</h2><div className="mt-3">{children}</div></Card>
}

function ProfileFields({ fields }) {
  return <dl className="grid gap-x-4 gap-y-3 text-sm sm:grid-cols-2">{fields.map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-xs text-stone-500">{label}</dt><dd className="mt-1 whitespace-pre-wrap break-words text-stone-800">{value === 0 ? 0 : value || 'Not added yet'}</dd></div>)}</dl>
}

export function TutorMyProfile({ account }) {
  const user = account.user
  const query = useMyProfile()
  const profile = account.source === 'authenticated' ? query.profile : null
  const profileSkillsUnavailable = account.source === 'authenticated' && !profile && (query.isSuccess || query.provisioning)
  const actorId = useSessionUserId()
  const tutorToken = useTutorToken()
  const draft = profile?.tutor ?? {}
  const avatar = useAvatarImage(profile)
  const personal = profile ? { ...toPersonalValues(profile), location: formatLocation(profile.location) }
    : { fullName: user.name, phone: '', location: user.location, bio: user.bio ?? '' }
  const canEdit = Boolean(profile && account.source === 'authenticated' && PROFILE_ACTOR_ID.test(actorId ?? ''))
  const applications = useOffers(getApplications())
  const [editing, setEditing] = useState(false)
  const [updated, setUpdated] = useState(false)
  const [security, setSecurity] = useState('')
  const displayUser = { ...user, name: personal.fullName || user.name, initials: (personal.fullName || user.name).split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() }
  const subjects = profile ? '' : labels(user.subjects, SUBJECTS)
  const grades = profile ? '' : labels(user.grades, GRADES)
  const areas = profile ? draft.teachingAreas?.map(formatLocation).join(', ') : labels(user.teachingAreas, LOCATIONS)
  const modes = profile
    ? draft.teachingMode === 'BOTH' ? 'Online and in person' : formatTeachingMode(draft.teachingMode)
    : user.teachingModes?.map(formatTeachingMode).join(', ')
  const rate = profile
    ? draft.rates?.map(item => Number(item.amount).toLocaleString('en-US') + ' VND / ' + item.billingUnit.toLowerCase()).join(', ')
    : user.listedRate ? formatPriceRange(user.listedRate, { compact: false }) : ''
  const availability = !profile && user.preferredTimes?.length ? formatPreferredTimes(user.preferredTimes) : ''
  const experience = draft.experienceYears !== undefined && draft.experienceYears !== '' ? `${draft.experienceYears} years` : ''

  return <div className="tutor-my-profile"><HomeLayout
    header={<AppHeader logoSrc={logo} activeId={NAV_IDS.ME} userInitials={displayUser.initials} />}
    left={<ProfileSidebar user={displayUser} applications={applications} />}
    center={<div className="space-y-4">
      <Card padding="compact">
        <div className="flex flex-wrap items-center gap-3">
          <Avatar initials={displayUser.initials} name={displayUser.name} size="profile" {...avatar} />
          <div className="min-w-0 flex-1"><h1 className="text-lg font-semibold text-stone-900">My Profile</h1><p className="break-words font-medium">{displayUser.name}</p>{!profile && user.headline && <p className="mt-1 break-words text-sm text-stone-500">{user.headline}</p>}</div>
          <div className="flex flex-wrap gap-2">{user.roles.map(role => <Badge key={role}>{role.toUpperCase()}{account.source === 'sample' ? ' (test fixture)' : ''}</Badge>)}<Badge>Active mode: Tutor</Badge></div>
          {canEdit && !editing && <PillButton onClick={() => { setEditing(true); setUpdated(false) }}>Edit Profile</PillButton>}
        </div>
        {updated && <p role="status" className="mt-3 text-sm text-primary">Profile updated.</p>}
      </Card>
      <ProfileSection title="Personal information">
        {editing ? <EditProfileForm initialValues={personal} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setUpdated(true) }} /> : <>
        <ProfileFields fields={[
          ['Full name', personal.fullName], ['Email', user.email],
          ['Phone number', personal.phone], ['Location', profile ? personal.location : user.location],
        ]} />
        <h3 className="mt-3 text-xs text-stone-500">About me</h3><p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{(profile ? personal.bio : user.bio) || 'Not added yet'}</p></>}
      </ProfileSection>
      <ProfileSection title="Professional profile">
        <ProfileFields fields={[
          ['Education', profile?.educations?.map(item => item.degree || item.institutionName).join(', ')], ['Experience', experience],
          ['Certifications', draft.certificates?.map(item => item.certificateName).join(', ')],
        ]} />
      </ProfileSection>
      <ProfileSection title="Teaching capabilities">
        {profileSkillsUnavailable
          ? <p role="status" className="text-sm text-stone-600">Skills are not available in the current profile.</p>
          : account.source === 'authenticated' && PROFILE_ACTOR_ID.test(actorId ?? '') && tutorToken
          ? <TutorCapabilityEditor key={actorId} userId={actorId} />
          : <ProfileFields fields={[[ 'Subjects', subjects ], [ 'Grades', grades ]]} />}
      </ProfileSection>
      <ProfileSection title="Teaching information">
        <ProfileFields fields={[
          ['Teaching areas', areas], ['Teaching mode', modes], ['Listed rate', rate],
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
    <Dialog open={Boolean(security)} title={security || 'Account'} onClose={() => setSecurity('')} size="sm"><p className="text-sm leading-relaxed text-neutral-600">{security === 'Change Password' ? 'Password changes require backend support. No password has been changed.' : 'Account settings are unavailable until the backend contract is integrated.'}</p><PillButton className="mt-5" onClick={() => setSecurity('')}>Close</PillButton></Dialog>
  </div>
}
