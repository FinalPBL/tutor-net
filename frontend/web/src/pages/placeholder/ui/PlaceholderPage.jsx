import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { Link, useLocation } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { Card } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'

const ACTIVE_NAV_IDS = Object.freeze({
  [ROUTES.network]: NAV_IDS.NETWORK,
  [ROUTES.messaging]: NAV_IDS.MESSAGING,
  [ROUTES.notifications]: NAV_IDS.NOTIFICATIONS,
  [ROUTES.me]: NAV_IDS.ME,
})

export function PlaceholderPage({ title }) {
  const user = getCurrentUser()
  const location = useLocation()
  return (
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} activeId={ACTIVE_NAV_IDS[location.pathname]} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} />}
      center={<Card className="py-12 text-center"><h1 className="text-xl font-semibold text-stone-900">{title}</h1><p className="mt-2 text-sm text-stone-500">This area is coming soon.</p><Link to={ROUTES.home} className={getPillButtonClassName({ variant: 'solid', className: 'mt-5 inline-block' })}>Back to Home</Link></Card>}
    />
  )
}
