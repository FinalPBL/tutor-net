import { Link } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { useMyOffers } from '@/entities/opportunity'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { BellIcon, FeatureUnavailable, PageHeaderCard } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import './notifications.css'

// The Notification service rejects Identity access tokens on `dev` (BE-027; fixed on its feature
// branch, not merged), so there is no real inbox yet. The page keeps its place and says so instead
// of showing a sample inbox. Offer and match updates are on the pages that own them.
export function NotificationsPage() {
  const user = getCurrentUser()
  const tutor = useAccountMode().mode === 'tutor'
  // The tutor's own offers (Marketplace) feed the sidebar's Your Applications card.
  const applications = useMyOffers({ enabled: tutor }).data ?? []
  return <div className="notifications-page">
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} applications={applications} />}
      center={<section className="space-y-4" aria-label="Notifications">
        <PageHeaderCard title="Notifications" subtitle="Updates about your requests, offers and matches." />
        <FeatureUnavailable title="Notifications are not available yet" icon={<BellIcon />}
          action={<Link to={tutor ? ROUTES.myApplications : ROUTES.myRequests} className={getPillButtonClassName({ variant: 'solid' })}>{tutor ? 'Check My Applications' : 'Check My Requests'}</Link>}>
          TutorNET’s notification service is not connected yet, so nothing is shown here. Until then, new offers and matches appear on {tutor ? 'My Applications and My Teaching' : 'My Requests and My Learning'}.
        </FeatureUnavailable>
      </section>}
    />
  </div>
}
