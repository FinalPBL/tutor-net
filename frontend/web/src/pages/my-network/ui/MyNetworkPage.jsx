import { Link } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { Card, PageHeaderCard, HOME_STYLES } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { SuggestedPeople } from '@/widgets/home-sidebar/ui/SuggestedPeople'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import './network.css'

// My Network on the Social Graph (PR #93): People you may know with Follow. The Social Graph has
// no API that lists who you follow, your followers or your connections, so those sections say
// they are not available instead of inventing people or counts (BACKEND_CONTRACT_GAP). Tutoring
// matches (a different thing) live on My Learning / My Teaching.
export function MyNetworkPage() {
  const user = getCurrentUser()
  const tutor = useAccountMode().mode === 'tutor'
  const matches = tutor ? ROUTES.myTeaching : ROUTES.myLearning
  return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} />}
    center={<div className="network-page space-y-4">
      <PageHeaderCard title="My Network" subtitle="Grow your learning community, one connection at a time." />
      <Card padding="compact" className="sm:p-5">
        <h2 className={HOME_STYLES.cardTitle}>People you may know</h2>
        <p className="mt-1 text-sm text-stone-500">People followed by those you follow.</p>
        <SuggestedPeople unavailable={<p role="status" className="mt-3 text-sm leading-relaxed text-stone-600">Suggestions are not available right now. Following, followers and connections lists are not available yet. <Link to={matches} className="network-link">{tutor ? 'Go to My Teaching' : 'Go to My Learning'}</Link></p>}
          footer={<p className="mt-4 border-t border-stone-100 pt-3 text-xs leading-relaxed text-stone-500">Following, followers and connections lists are not available yet. <Link to={matches} className="network-link">{tutor ? 'Go to My Teaching' : 'Go to My Learning'}</Link></p>} />
      </Card>
    </div>}

  />
}
