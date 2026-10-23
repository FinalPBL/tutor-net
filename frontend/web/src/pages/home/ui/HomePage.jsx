import { useState } from 'react'
import { ApplyOpportunityModal } from '@/features/apply-opportunity'
import { addOffer, getApplications, getRecommendedOpportunities, useOffers } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeFeed } from '@/widgets/home-feed'
import { HomeLayout } from '@/widgets/home-layout'
import { HomeSidebar } from '@/widgets/home-sidebar'
import { ProfileSidebar } from '@/widgets/profile-sidebar'

export function HomePage() {
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
  const [selectedOpportunity, setSelectedOpportunity] = useState(null)
  const user = { ...getCurrentUser(), applicationsCount: applications.length }

  function submitOffer(offer) {
    addOffer(selectedOpportunity, offer)
    setSelectedOpportunity(null)
  }

  const header = (
    <AppHeader
      logoSrc={logoSrc}
      activeId={NAV_IDS.HOME}
      userInitials={user.initials}
    />
  )

  return (
    <>
    <HomeLayout
      header={header}
      left={<ProfileSidebar user={user} applications={applications} />}
      center={<HomeFeed userInitials={user.initials} posts={posts} applications={applications} onApply={setSelectedOpportunity} />}
      right={
        <HomeSidebar
          opportunities={getRecommendedOpportunities(posts, applications)}
          applications={applications}
          onApply={setSelectedOpportunity}
          people={getSuggestedPeople()}
        />
      }
    />
    {selectedOpportunity && <ApplyOpportunityModal key={selectedOpportunity.id} opportunity={selectedOpportunity} onClose={() => setSelectedOpportunity(null)} onSubmit={submitOffer} />}
    </>
  )
}
