import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useNavigate } from 'react-router-dom'
import { LearnerDashboardActions } from '@/features/learner-dashboard/ui/LearnerDashboardActions'
import { resetMockOnboarding, getMockLearnerUser, useMockOnboarding } from '@/entities/onboarding'
import { Card } from '@/shared/ui'
import { ROLES, FEED_ITEM_TYPES } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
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

export function HomePage({ previewRole }) {
  const account = useAccountMode()
  const preview = useMockOnboarding()
  const navigate = useNavigate()
  const learnerPreview = account.mode === ROLES.LEARNER
  const previewTitle = learnerPreview ? 'Learner' : 'Tutor'
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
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
    {previewRole && <div role="status" className="flex flex-wrap items-center justify-between gap-3 border-b border-primary/20 bg-primary/5 px-5 py-3 text-sm text-primary">
      <p>{previewTitle} preview — email verified. No authenticated session has been created.</p>
      <button type="button" className="font-semibold underline focus-visible:outline-2 focus-visible:outline-primary" onClick={() => { resetMockOnboarding(); navigate(ROUTES.register) }}>Exit preview</button>
    </div>}
    {account.source === 'sample' && <p role="status" className="bg-primary/5 px-5 py-3 text-sm text-primary">Learner demo — authenticated account roles are unavailable. No permissions have changed.</p>}
    <HomeLayout
      header={header}
      left={previewRole ? <Card><h2 className="text-lg font-semibold">Your {previewTitle.toLowerCase()} preview</h2><p className="mt-3 text-sm text-neutral-600">{learnerPreview ? 'Find tutors, post learning requests, and manage tutor applications.' : 'Discover teaching opportunities, apply to tutoring requests, and build your professional profile.'}</p></Card> : <ProfileSidebar user={user} applications={applications} />}
      center={<>{previewRole && learnerPreview && <LearnerDashboardActions />}<HomeFeed user={user} userInitials={user.initials} posts={learnerPreview ? posts.filter(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST) : posts} applications={applications} onApply={setSelectedOpportunity} composerUser={learnerPreview ? { ...user, ...(previewRole ? getMockLearnerUser(preview) : {}), roles: [ROLES.LEARNER] } : user} onCreateRequest={previewRole ? () => navigate(ROUTES.createLearningRequest) : undefined} /></>}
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
