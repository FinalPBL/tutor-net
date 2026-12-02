import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ROLES, FEED_ITEM_TYPES } from '@/shared/constants'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { useState } from 'react'
import { ApplyOpportunityModal } from '@/features/apply-opportunity'
import { addOffer, getApplications, getRecommendedOpportunities, useOffers } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { socialApiEnabled, useSocialHomeFeed } from '@/features/feed/model/useSocialHomeFeed'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeFeed } from '@/widgets/home-feed'
import { HomeLayout } from '@/widgets/home-layout'
import { HomeSidebar } from '@/widgets/home-sidebar'
import { ProfileSidebar } from '@/widgets/profile-sidebar'

export function HomePage() {
  const account = useAccountMode()
  const learnerPreview = account.mode === ROLES.LEARNER
  const applications = useOffers(getApplications())
  const demoPosts = useFeedPosts()
  const socialFeed = useSocialHomeFeed()
  const posts = socialApiEnabled
    ? [...(socialFeed.data ?? []), ...demoPosts.filter(post => post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY)]
    : demoPosts
  const [selectedOpportunity, setSelectedOpportunity] = useState(null)
  const user = { ...getCurrentUser(), applicationsCount: applications.length, ...account.user }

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
    {account.source === 'sample' && <p role="status" className="bg-primary/5 px-5 py-3 text-sm text-primary">Learner demo — authenticated account roles are unavailable. No permissions have changed.</p>}
    <HomeLayout
      header={header}
      left={<ProfileSidebar user={user} applications={applications} />}
      center={<>{socialApiEnabled && socialFeed.isError && <p role="alert">Could not load social posts.</p>}<HomeFeed user={user} userInitials={user.initials} posts={learnerPreview ? posts.filter(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST) : posts} applications={applications} onApply={setSelectedOpportunity} composerUser={user} /></>}
      right={learnerPreview ? <PeopleYouMayKnow people={getSuggestedPeople()} /> :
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
