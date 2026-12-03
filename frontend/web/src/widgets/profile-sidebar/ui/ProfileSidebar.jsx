import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { formatLocation, getLearnerCompletion, initialsOf, useAvatarImage, useMyProfile } from '@/entities/profile'
import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Avatar, Badge, Card, HOME_STYLES } from '@/shared/ui'

import { ROLES, VERIFICATION_STATUS } from '@/shared/constants'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { SidebarStatCard } from '@/widgets/profile-sidebar/ui/SidebarStatCard'

const VERIFICATION_LABELS = {
  [VERIFICATION_STATUS.VERIFIED]: 'Verified',
  [VERIFICATION_STATUS.PENDING]: 'Verification pending',
  [VERIFICATION_STATUS.REJECTED]: 'Verification rejected',
}

const FOOTER_LINKS = ['About', 'Help', 'Press', 'API', 'Jobs', 'Privacy', 'Terms', 'Locations', 'Language', 'DUT Verified']
const RATE_SUFFIX = { HOUR: 'hour', SESSION: 'session', MONTH: 'month' }
const formatRate = rate => `${Number(rate.amount).toLocaleString('en-US')} VND / ${RATE_SUFFIX[rate.billingUnit] ?? 'unit'}`
const COPYRIGHT = '© 2026 TUTORNET FROM DUT'

export function ProfileSidebar({ user, applications = [], applicationsActive = false, requestCount, showConnections = true }) {
  const account = useAccountMode()
  const { profile } = useMyProfile()
  const avatar = useAvatarImage(profile)
  const isLearner = account.mode === ROLES.LEARNER
  const baseUser = account.user ?? user
  const displayUser = profile?.fullName ? { ...baseUser, name: profile.fullName, initials: initialsOf(profile.fullName) } : baseUser
  const learnerGrade = profile?.learner?.currentGrade
  const learnerLocation = formatLocation(profile?.location)
  const completion = getLearnerCompletion(profile)
  // Tutor details come from the Profile Service tutor section (no headline or rating in the contract).
  const tutorProfile = profile?.tutor ?? null
  const listedRate = tutorProfile?.rates?.find(rate => rate.billingUnit === 'HOUR') ?? tutorProfile?.rates?.[0] ?? null
  return (
    <>
      <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="flush" className="overflow-hidden text-center">
        <div className="h-12 bg-gradient-to-r from-primary to-rose-200" />
        <div className="p-5 pb-4">
          <Avatar initials={displayUser.initials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" className="-mt-8 border-4 border-white" />
          <h2 className="mt-2 text-lg font-semibold text-stone-900">{displayUser.name}</h2>
          {isLearner ? <>
            <Badge>Learner</Badge>
            {learnerLocation && <p className="mt-1 text-xs text-stone-500">{learnerLocation}</p>}
            {learnerGrade && <dl className="mt-3 space-y-1 text-left text-xs text-stone-600">
              <div className="flex justify-between gap-3"><dt className="text-stone-500">Grade</dt><dd className="font-medium text-stone-800">{learnerGrade}</dd></div>
            </dl>}
            {profile && <p className="mt-2 text-xs text-stone-600">{completion.status} · {completion.summary}</p>}
            {profile && <Link to={`${ROUTES.learnerCompletion}?next=profile`} className="mt-3 inline-block text-xs font-semibold text-primary underline">
              {completion.complete ? 'Edit learner profile' : 'Complete learner profile'}
            </Link>}
          </> : <>
            <Badge>Tutor</Badge>
            {tutorProfile && VERIFICATION_LABELS[tutorProfile.verificationStatus] && <Badge>{VERIFICATION_LABELS[tutorProfile.verificationStatus]}</Badge>}
            {learnerLocation && <p className="mt-1 text-xs text-stone-500">{learnerLocation}</p>}
            {profile && !tutorProfile && <Link to={ROUTES.me} className="mt-3 inline-block text-xs font-semibold text-primary underline">Set up tutor profile</Link>}
          </>}
        </div>
      </Card></div>

      {isLearner && <SidebarStatCard title="My Requests" subtitle="Manage your requests" count={requestCount} linkTarget={ROUTES.myRequests} density="compact" />}
      {!isLearner && <SidebarStatCard title="Find Requests" subtitle="Discover tutoring opportunities" linkTarget={ROUTES.findRequests} density="compact" />}
      {!isLearner && <SidebarStatCard title={listedRate ? formatRate(listedRate) : 'Rate not added yet'} subtitle="Your listed rate" />}
      {/* Connections come from the Social Graph service, not available yet: no count is invented.
          Pages where it adds nothing (My Learning, My Teaching) hide it. */}
      {showConnections && <SidebarStatCard title="Connections" subtitle="Not available yet" linkTarget={ROUTES.network} />}
      {!isLearner && <ApplicationsSummaryCard applications={applications} active={applicationsActive} />}

      <footer className={HOME_STYLES.footer}>
        <p className={HOME_STYLES.footerLinks}>
          {FOOTER_LINKS.map((link) => (
            <span key={link} className={HOME_STYLES.footerLink}>{link}</span>
          ))}
        </p>
        <p className="mt-2">{COPYRIGHT}</p>
      </footer>
    </>
  )
}
