import { useNetwork, getConnectionsCount } from '@/entities/user'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Avatar, Badge, Card, HOME_STYLES } from '@/shared/ui'

import { SUBJECTS, VERIFICATION_STATUS } from '@/shared/constants'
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

export function ProfileSidebar({ user, applications = [], applicationsActive = false }) {
  const network = useNetwork()
  return (
    <>
      <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="flush" className="overflow-hidden text-center">
        <div className="h-12 bg-gradient-to-r from-primary to-rose-200" />
        <div className="p-5 pb-4">
          <Avatar initials={user.initials} size="profile" className="-mt-8 border-4 border-white" />
          <h2 className="mt-2 text-lg font-semibold text-stone-900">{user.name}</h2>
          <Badge>{VERIFICATION_LABELS[user.verificationStatus]}</Badge>
          <p className="text-sm text-stone-500">{user.headline}</p>
          <p className="text-xs text-stone-500">{user.location}</p>
          <div className="mt-2 flex flex-wrap justify-center gap-2">
            {user.subjects.slice(0, MAX_SUBJECT_CHIPS).map((subject) => (
              <Badge key={subject}>{SUBJECTS.find(item => item.id === subject)?.name}</Badge>
            ))}
          </div>
          <p className="mt-2 text-sm text-stone-600">
            {user.rating} ★ rating · {pluralize(user.reviewCount, 'review')}
          </p>
          {user.isOpenForRequests && (
            <p className="mt-1 flex items-center justify-center gap-1.5 text-xs text-stone-500">
              <span className="h-1.5 w-1.5 rounded-full bg-green-600" />
              Open for new requests
            </p>
          )}
        </div>
      </Card></div>

      <SidebarStatCard title={formatPriceRange(user.listedRate)} subtitle="Your listed rate" />
      <SidebarStatCard title="Connections" subtitle="Grow your network" count={getConnectionsCount(network)} linkTarget={ROUTES.network} />
      <ApplicationsSummaryCard applications={applications} active={applicationsActive} />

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
