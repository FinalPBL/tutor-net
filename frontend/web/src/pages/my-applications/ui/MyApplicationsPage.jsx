import { openOpportunityConversation } from '@/entities/conversation'
import { NETWORK_PEOPLE } from '@/entities/user'
import { getMessagingView, rememberMessagingView } from '@/pages/messaging/model/messagingViewState'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { useId, useLayoutEffect, useMemo, useRef } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { getApplications, getApplicationSummary, getRecommendedOpportunities, sortApplicationsBySentTime, useOffers, useSavedOpportunity, withdrawOffer } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { OpportunityCardBody } from '@/entities/opportunity'
import { OfferSummary, OpportunityPrimaryAction } from '@/features/send-offer'
import { OFFER_STATUS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { Card, Chip, PostHeader } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'
import logoSrc from '@/shared/assets/logo.png'
import { getCurrentUser } from '@/entities/user'
import './myApplications.css'

const listPositions = new Map()

const STATUS_TABS = [
  { id: 'all', label: 'All' },
  { id: OFFER_STATUS.PENDING, label: 'Pending' },
  { id: OFFER_STATUS.ACCEPTED, label: 'Accepted' },
  { id: OFFER_STATUS.REJECTED, label: 'Not selected' },
]

function ApplicationCard({ post, application, onOpen, onWithdraw, onMessage }) {
  const [saved, toggleSaved] = useSavedOpportunity(post.request.id)
  return (
    <Card as="article" padding="flush">
      <PostHeader variant="list" author={post.author} saved={saved} onToggleSaved={toggleSaved} />
      <OpportunityCardBody
        variant="application"
        density="compact"
        opportunity={post.request}
        offer={application}
        applications={[application]}
        onOpen={onOpen}
        canApply
        renderAction={action => <OpportunityPrimaryAction action={action} onWithdraw={onWithdraw} onMessage={onMessage} />}
      />
      <OfferSummary offer={application} />
    </Card>
  )
}

function ApplicationSummary({ summary }) {
  const acceptedPercent = Math.round(summary.acceptedShare * 100)
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Application summary</h2>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div><dt className="text-stone-500">All</dt><dd className="font-semibold">{summary.totals.all}</dd></div>
        <div><dt className="text-stone-500">Pending</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.PENDING]}</dd></div>
        <div><dt className="text-stone-500">Accepted</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.ACCEPTED]}</dd></div>
        <div><dt className="text-stone-500">Not selected</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.REJECTED]}</dd></div>
      </dl>
      <p className="mt-4 text-sm text-stone-600">{acceptedPercent}% of your offers were accepted</p>
    </Card>
  )
}

export function MyApplicationsPage() {
  const tabsId = useId()
  const navigate = useNavigate()
  function message(post) {
    const id = openOpportunityConversation(post, NETWORK_PEOPLE)
    if (!id) return
    rememberMessagingView({ ...getMessagingView(), activeId: id, folder: 'focused', search: '' })
    navigate(ROUTES.messaging)
  }
  const location = useLocation()
  const listRef = useRef(null)
  const listKey = location.pathname + location.search
  useLayoutEffect(() => {
    const list = listRef.current
    list.scrollTop = listPositions.get(listKey) ?? 0
    return () => { listPositions.set(listKey, list.scrollTop) }
  }, [listKey])
  const [searchParams, setSearchParams] = useSearchParams()
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
  const user = useMemo(() => getCurrentUser(), [])
  const summary = getApplicationSummary(applications)
  const activeStatus = searchParams.get('status') ?? 'all'
  const sortedApplications = sortApplicationsBySentTime(applications)
  const items = sortedApplications
    .filter(application => activeStatus === 'all' || application.status === activeStatus)
    .map(application => ({ application, post: posts.find(item => item.request?.id === application.opportunityId) }))
    .filter(item => item.post)
  const recommendations = getRecommendedOpportunities(posts, applications)
  const setStatus = status => {
    const next = new URLSearchParams(searchParams)
    if (status === 'all') next.delete('status')
    else next.set('status', status)
    setSearchParams(next, { replace: true })
  }
  const openDetail = opportunityId => navigate(ROUTES.opportunityDetail(opportunityId), { state: { applicationsReturnTo: location.pathname + location.search } })

  const right = <div className="space-y-4"><ApplicationSummary summary={summary} /><RecommendedOpportunities opportunities={recommendations} applications={applications} onApply={opportunity => openDetail(opportunity.id)} /></div>

  return <div className="my-applications-layout"><HomeLayout
    header={<AppHeader logoSrc={logoSrc} activeId={undefined} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} applicationsActive />}
    center={<section className="my-applications-workspace">
      <div ref={listRef} className="my-applications-list">
      <Card padding="compact" className="my-applications-heading">
        <h1 className="text-lg font-semibold leading-snug text-stone-900">My Applications</h1>
        <p className="mt-1 text-xs leading-relaxed text-stone-500">Track your offers to learners and parents.</p>
      </Card>
      <div data-testid="my-applications-sticky-header" className="my-applications-toolbar">
        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Application status" onKeyDown={handleTabKeyDown}>
        {STATUS_TABS.map(tab => {
          const count = tab.id === 'all' ? applications.length : applications.filter(application => application.status === tab.id).length
          const selected = activeStatus === tab.id
          return <Chip key={tab.id} size="sm" tone="application" selected={selected} showSelectedIcon={false} onClick={() => setStatus(tab.id)} role="tab" id={`${tabsId}-${tab.id}`} aria-controls={`${tabsId}-panel`} tabIndex={selected || (!STATUS_TABS.some(item => item.id === activeStatus) && tab.id === 'all') ? 0 : -1} aria-selected={selected}>{tab.label} ({count})</Chip>
        })}
        </div>
      </div>
      <div id={`${tabsId}-panel`} role="tabpanel" aria-labelledby={STATUS_TABS.some(tab => tab.id === activeStatus) ? `${tabsId}-${activeStatus}` : `${tabsId}-all`} tabIndex={0} className="space-y-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
      {!items.length ? <Card className="py-12 text-center"><h2 className="text-lg font-semibold">No applications</h2><p className="mt-2 text-sm text-stone-500">There are no applications in this tab.</p></Card> : items.map(({ application, post }) => (
        <ApplicationCard key={application.id} post={post} application={application} onOpen={() => openDetail(application.opportunityId)} onWithdraw={() => withdrawOffer(application.opportunityId)} onMessage={() => message(post)} />
      ))}
      <div className="hidden min-[768px]:block min-[1024px]:hidden">{right}</div>
      </div>
      </div>
    </section>}
    right={right}
  /></div>
}
