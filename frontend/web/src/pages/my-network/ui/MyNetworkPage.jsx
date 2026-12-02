import { Link } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { useMyOffers } from '@/entities/opportunity'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { Card, FeatureUnavailable, PageHeaderCard, HOME_STYLES, UsersIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import './network.css'

// Connections, invitations, recommendations and following come from the Social Graph service,
// which is not merged into `dev` yet. The page keeps its sections and says that they are not
// available, instead of showing sample people. Tutoring matches (a different thing) are real and
// live on My Learning / My Teaching.
export function MyNetworkPage() {
  const user = getCurrentUser()
  const tutor = useAccountMode().mode === 'tutor'
  // The tutor's own offers (Marketplace) feed the sidebar's Your Applications card.
  const applications = useMyOffers({ enabled: tutor }).data ?? []
  const matches = tutor ? ROUTES.myTeaching : ROUTES.myLearning
  return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} />}
    center={<div className="network-page space-y-4">
      <PageHeaderCard title="My Network" subtitle="Grow your learning community, one connection at a time." />
      <FeatureUnavailable title="Connections are not available yet" icon={<UsersIcon />}
        action={<Link to={matches} className="network-link">{tutor ? 'See the learners you teach in My Teaching' : 'See your tutors in My Learning'}</Link>}>
        Connection invitations, people you may know and following will appear here once TutorNET’s social graph service is connected. No sample people are shown.
      </FeatureUnavailable>
    </div>}
    right={<div className="network-page space-y-4">
      <Card><h2 className={HOME_STYLES.cardTitle}>Network overview</h2>
        <p className="mt-3 text-sm text-stone-600">Invitations, connections and follows will be counted here when connections are available.</p>
      </Card>
    </div>}
  />
}
