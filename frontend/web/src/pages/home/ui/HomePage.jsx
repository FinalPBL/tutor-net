import { useMemo } from 'react'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ROLES, FEED_ITEM_TYPES } from '@/shared/constants'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { describeRequest, getMarketplaceLoadErrorMessage, useMyOffers, useOpenOpportunities } from '@/entities/opportunity'
import { getSocialErrorMessage, useSocialPosts } from '@/entities/post'
import { useSessionUserId } from '@/entities/profile'
import { useSkillLookup } from '@/entities/skill'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeFeed } from '@/widgets/home-feed'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'

const EMPTY = []
const time = value => (value ? Date.parse(value) || 0 : 0)

// Home: Social Content posts for everyone; tutors also see OPEN Marketplace requests (newest
// first, own requests excluded) and their own offer status. Suggested people stay sample data
// (Social Graph is not part of this build).
export function HomePage() {
  const account = useAccountMode()
  const tutorMode = account.mode === ROLES.TUTOR
  const userId = useSessionUserId()
  const posts = useSocialPosts()
  const open = useOpenOpportunities({ enabled: tutorMode })
  const offers = useMyOffers({ enabled: tutorMode })
  const lookup = useSkillLookup()
  const myOffers = offers.data ?? EMPTY
  const user = { ...getCurrentUser(), applicationsCount: myOffers.length, ...account.user }

  const items = useMemo(() => {
    const social = (posts.data?.pages ?? EMPTY).flatMap(page => page.items).map(post => ({ id: `post-${post.id}`, type: FEED_ITEM_TYPES.SOCIAL_POST, createdAt: post.createdAt, post }))
    if (!tutorMode) return social
    const offerFor = new Map(myOffers.map(offer => [offer.opportunityId, offer]))
    const requests = (open.data?.pages ?? EMPTY).flat().filter(request => request.learnerUserId !== userId).map(request => ({
      id: `request-${request.id}`, type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY, createdAt: time(request.createdAt),
      request, view: describeRequest(request, lookup), offer: offerFor.get(request.id),
    }))
    return [...social, ...requests].sort((a, b) => b.createdAt - a.createdAt)
  }, [posts.data, open.data, tutorMode, myOffers, userId, lookup])

  const loading = posts.isPending || (tutorMode && open.isPending)
  const error = posts.isError ? getSocialErrorMessage(posts.error, 'load') : tutorMode && open.isError ? getMarketplaceLoadErrorMessage(open.error) : null
  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.HOME} userInitials={user.initials} />

  return (
    <HomeLayout
      header={header}
      left={<ProfileSidebar user={user} applications={myOffers} />}
      center={<HomeFeed userInitials={user.initials} items={items} composerUser={user}
        loading={loading} error={error} onRetry={() => { posts.refetch(); if (tutorMode) open.refetch() }}
        hasMore={Boolean(posts.hasNextPage || (tutorMode && open.hasNextPage))} loadingMore={posts.isFetchingNextPage || open.isFetchingNextPage}
        onLoadMore={() => { if (posts.hasNextPage) posts.fetchNextPage(); if (tutorMode && open.hasNextPage) open.fetchNextPage() }} />}
      right={<PeopleYouMayKnow people={getSuggestedPeople()} />}
    />
  )
}
