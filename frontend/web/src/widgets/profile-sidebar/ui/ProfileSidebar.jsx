import { useNetwork, getConnectionsCount } from '@/entities/user'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { formatLocation, getLearnerCompletion, initialsOf, useAvatarImage, useMyProfile } from '@/entities/profile'
import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Avatar, Badge, Card, HOME_STYLES } from '@/shared/ui'

import { ROLES, SUBJECTS, VERIFICATION_STATUS } from '@/shared/constants'
import { formatPriceRange, pluralize } from '@/shared/utils'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { SidebarStatCard } from '@/widgets/profile-sidebar/ui/SidebarStatCard'

const VERIFICATION_LABELS = {
  [VERIFICATION_STATUS.VERIFIED]: 'Verified',
  [VERIFICATION_STATUS.PENDING]: 'Verification pending',
  [VERIFICATION_STATUS.REJECTED]: 'Verification rejected',
}

const FOOTER_LINKS = ['About', 'Help', 'Press', 'API', 'Jobs', 'Privacy', 'Terms', 'Locations', 'Language', 'DUT Verified']
const MAX_SUBJECT_CHIPS = 2
const COPYRIGHT = '© 2026 TUTORNET FROM DUT'

export function ProfileSidebar({ user, applications = [], applicationsActive = false, requestCount }) {
  const network = useNetwork()
  const account = useAccountMode()
  const { profile } = useMyProfile()
  const avatar = useAvatarImage(profile)
  const isLearner = account.mode === ROLES.LEARNER
  const baseUser = account.user ?? user
  const displayUser = profile?.fullName ? { ...baseUser, name: profile.fullName, initials: initialsOf(profile.fullName) } : baseUser
  const learnerGrade = profile?.learner?.currentGrade
  const learnerLocation = formatLocation(profile?.location)
  const completion = getLearnerCompletion(profile)
  return (
    <>
      <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="flush" className="overflow-hidden text-center">
        <div className="h-12 bg-gradient-to-r from-primary to-rose-200" />
        <div className="p-5 pb-4">
          <Avatar initials={displayUser.initials} name={profile?.fullName ?? ''} src={isLearner ? avatar.src : null} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" className="-mt-8 border-4 border-white" />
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
            <Badge>{VERIFICATION_LABELS[displayUser.verificationStatus]}</Badge>
            <p className="text-sm text-stone-500">{displayUser.headline}</p>
            <p className="text-xs text-stone-500">{displayUser.location}</p>
            <div className="mt-2 flex flex-wrap justify-center gap-2">
              {(displayUser.subjects ?? []).slice(0, MAX_SUBJECT_CHIPS).map((subject) => (
                <Badge key={subject}>{SUBJECTS.find(item => item.id === subject)?.name}</Badge>
              ))}
            </div>
            {displayUser.rating != null && <p className="mt-2 text-sm text-stone-600">
              {displayUser.rating} ★ rating · {pluralize(displayUser.reviewCount ?? 0, 'review')}
            </p>}
            {displayUser.isOpenForRequests && (
              <p className="mt-1 flex items-center justify-center gap-1.5 text-xs text-stone-500">
                <span className="h-1.5 w-1.5 rounded-full bg-green-600" />
                Open for new requests
              </p>
            )}
          </>}
        </div>
      </Card></div>

      {isLearner && <SidebarStatCard title="My Requests" subtitle="Manage your requests" count={requestCount} active linkTarget={ROUTES.myRequests} density="compact" />}
      {!isLearner && <SidebarStatCard title="Find Requests" subtitle="Discover tutoring opportunities" linkTarget={ROUTES.findRequests} density="compact" />}
      {!isLearner && <SidebarStatCard title={displayUser.listedRate ? formatPriceRange(displayUser.listedRate) : 'Rate not added yet'} subtitle="Your listed rate" />}
      <SidebarStatCard title="Connections" subtitle="Grow your network" count={getConnectionsCount(network)} linkTarget={ROUTES.network} />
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
