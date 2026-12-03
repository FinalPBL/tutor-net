import { useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { CreateTutorRequestModal } from '@/features/create-tutor-request'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { getCancelOpportunityErrorMessage, getMyOpportunitiesErrorMessage, isAbortedRequest, LearningRelationshipsCard, MARKETPLACE_STATUS, useCancelOpportunity, useMyOpportunities, useOffersForOpportunities } from '@/entities/opportunity'
import { hasLearnerRole, useSessionRoles } from '@/entities/session'
import { useSkillLookup } from '@/entities/skill'
import { getCurrentUser } from '@/entities/user'
import { Card, Chip, ConfirmDialog, FileIcon, PageHeaderCard, PillButton, SearchIcon } from '@/shared/ui'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { describeRequest, matchesSearch, STATUS_LABELS, summarizeOffers } from '../model/requestView'
import { MyRequestCard } from './MyRequestCard'
import { RequestDetailsModal } from './RequestDetailsModal'

// Marketplace statuses (OPEN, CLOSED = an offer was accepted, CANCELLED = withdrawn by the Learner),
// plus Awaiting Reply: OPEN requests with at least one PENDING offer (from the offers API).
const AWAITING = 'awaiting'
const STATUS_FILTERS = [
  { id: 'all', label: 'All Requests' },
  { id: AWAITING, label: 'Awaiting Reply' },
  ...Object.values(MARKETPLACE_STATUS).map(status => ({ id: status, label: STATUS_LABELS[status] })),
]
const OFFERS_STALE_TIME = 30_000
// The offers section of the request page (MarketplaceOpportunityDetailPage).
const TUTOR_OFFERS_ANCHOR = 'tutor-offers'

function RequestSummary({ requests }) {
  const count = status => requests.filter(request => request.status === status).length
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Request overview</h2>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div><dt className="text-stone-500">All requests</dt><dd className="font-semibold">{requests.length}</dd></div>
        {Object.values(MARKETPLACE_STATUS).map(status => (
          <div key={status}><dt className="text-stone-500">{STATUS_LABELS[status]}</dt><dd className="font-semibold">{count(status)}</dd></div>
        ))}
      </dl>
    </Card>
  )
}

function StateCard({ title, text, action, role }) {
  return (
    <Card className="flex flex-col items-center px-6 py-12 text-center">
      <span className="flex h-14 w-14 items-center justify-center rounded-full bg-primary/10 text-primary"><FileIcon className="h-7 w-7" /></span>
      <h2 className="mt-4 text-lg font-semibold" role={role}>{title}</h2>
      <p className="mt-2 max-w-sm text-sm leading-relaxed text-stone-500">{text}</p>
      {action && <div className="mt-4">{action}</div>}
    </Card>
  )
}

function LoadingCards() {
  return (
    <div role="status" aria-label="Loading your requests" className="page-stack">
      {[0, 1].map(item => <Card key={item} padding="compact"><div className="h-28 animate-pulse rounded-lg bg-stone-100" /></Card>)}
    </div>
  )
}

export function MyRequestsPage() {
  const account = useAccountMode()
  const user = account.user ?? getCurrentUser()
  const roles = useSessionRoles()
  const learner = hasLearnerRole(roles)
  const mine = useMyOpportunities({ enabled: learner })
  const lookup = useSkillLookup()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const [creating, setCreating] = useState(false)
  const [detail, setDetail] = useState(null)
  const [notice, setNotice] = useState('')
  const [editing, setEditing] = useState(null)
  const [closing, setClosing] = useState(null)
  const [actionError, setActionError] = useState('')
  const cancel = useCancelOpportunity()
  const confirmClose = async () => {
    const request = closing
    setClosing(null)
    setActionError('')
    try {
      const closed = await cancel.mutateAsync(request.id)
      setNotice(`Tutoring request "${closed.title}" cancelled. Pending tutor offers were declined.`)
    } catch (error) {
      if (!isAbortedRequest(error)) setActionError(getCancelOpportunityErrorMessage(error))
    }
  }
  const activeStatus = searchParams.get('status') ?? 'all'
  const search = searchParams.get('search') ?? ''
  const all = useMemo(() => mine.data ?? [], [mine.data])
  const offerQueries = useOffersForOpportunities(all.map(request => request.id), { enabled: learner, staleTime: OFFERS_STALE_TIME })
  const offersById = new Map(all.map((request, index) => [request.id, offerQueries[index]]))
  const awaitingIds = new Set(all.filter((request, index) => request.status === MARKETPLACE_STATUS.OPEN && summarizeOffers(offerQueries[index]?.data).pending > 0).map(request => request.id))
  const awaitingKey = [...awaitingIds].join(',')
  const rows = useMemo(() => {
    const awaiting = new Set(awaitingKey ? awaitingKey.split(',') : [])
    return all
      .map(request => ({ request, view: describeRequest(request, lookup) }))
      .filter(({ request }) => activeStatus === 'all' || (activeStatus === AWAITING ? awaiting.has(request.id) : request.status === activeStatus))
      .filter(({ request, view }) => matchesSearch(request, view, search))
  }, [all, lookup, activeStatus, search, awaitingKey])
  const offersLoading = offerQueries.some(query => query.isPending && query.fetchStatus !== 'idle')

  const setQuery = (key, value) => setSearchParams(current => {
    const next = new URLSearchParams(current)
    if (value && value !== 'all') next.set(key, value)
    else next.delete(key)
    return next
  }, { replace: true })

  let content
  if (!learner) {
    content = <StateCard role="alert" title="Learner role required" text="My Requests is available to accounts with the Learner role. Your account can’t post tutoring requests." />
  } else if (mine.isPending) {
    content = <LoadingCards />
  } else if (mine.isError) {
    content = <StateCard role="alert" title="Couldn’t load your requests" text={getMyOpportunitiesErrorMessage(mine.error)} action={<PillButton variant="solid" onClick={() => mine.refetch()} disabled={mine.isFetching}>{mine.isFetching ? 'Retrying…' : 'Try again'}</PillButton>} />
  } else if (!all.length) {
    content = <StateCard title="Create your first request" text="Post your learning goals and find the right tutor for you." />
  } else if (!rows.length && activeStatus === AWAITING) {
    content = offersLoading ? <LoadingCards /> : <StateCard title="No offers awaiting your reply" text="When a tutor sends an offer on one of your open requests, it appears here." />
  } else if (!rows.length) {
    content = <StateCard title="No matching requests" text="Try another status or search term." />
  } else {
    content = rows.map(({ request, view }) => (
      <MyRequestCard key={request.id} request={request} view={view} offers={offersById.get(request.id)} onOpen={() => setDetail({ request, view })}
        onOffers={() => navigate({ pathname: ROUTES.opportunityDetail(request.id), hash: TUTOR_OFFERS_ANCHOR }, { state: { origin: 'my-requests' } })}
        onEdit={() => { setNotice(''); setActionError(''); setEditing(request) }}
        onClose={() => { setNotice(''); setActionError(''); setClosing(request) }}
        busy={cancel.isPending && cancel.variables === request.id} />
    ))
  }

  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.MY_REQUESTS} userInitials={user.initials} />
  const ready = learner && mine.isSuccess
  return (
    <>
      <HomeLayout
        header={header}
        left={<ProfileSidebar user={user} requestCount={ready ? all.length : undefined} />}
        center={
          <section className="page-stack">
            <PageHeaderCard title="My Requests" subtitle="Manage your tutoring requests and track tutor applications.">
              {learner && <PillButton variant="solid" onClick={() => setCreating(true)}>Create Request</PillButton>}
            </PageHeaderCard>
            {learner && (
              <Card padding="compact" className="space-y-3">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
                  <label className="flex h-10 min-w-0 flex-1 items-center gap-2 rounded-lg border border-stone-200 bg-white px-3 focus-within:border-primary focus-within:ring-2 focus-within:ring-primary/20">
                    <SearchIcon className="h-4 w-4 shrink-0 text-stone-500" />
                    <input type="search" value={search} onChange={event => setQuery('search', event.target.value)} placeholder="Search your requests" aria-label="Search your requests" className="min-w-0 flex-1 bg-transparent text-sm outline-none" />
                  </label>
                  <span className="shrink-0 text-sm text-stone-500">{ready ? `${rows.length} shown` : ''}</span>
                </div>
                <div className="flex flex-wrap gap-2" role="tablist" aria-label="Request status">
                  {STATUS_FILTERS.map(filter => (
                    <Chip key={filter.id} selected={activeStatus === filter.id} size="sm" tone="application" showSelectedIcon={false} role="tab" aria-selected={activeStatus === filter.id} onClick={() => setQuery('status', filter.id)}>{filter.id === AWAITING && awaitingIds.size ? `${filter.label} (${awaitingIds.size})` : filter.label}</Chip>
                  ))}
                </div>
              </Card>
            )}
            {notice && <p role="status" className="rounded-lg bg-primary/5 px-4 py-3 text-sm text-primary">{notice}</p>}
            {actionError && <p role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-red-700">{actionError}</p>}
            {content}
          </section>
        }
        right={ready ? <div className="space-y-4"><RequestSummary requests={all} /><LearningRelationshipsCard role="learner" /></div> : null}
      />
      {creating && <CreateTutorRequestModal user={user} onClose={() => setCreating(false)} onSuccess={setNotice} />}
      {editing && <CreateTutorRequestModal user={user} request={editing} onClose={() => setEditing(null)} onSuccess={setNotice} />}
      <ConfirmDialog open={Boolean(closing)} title={closing ? `Cancel "${closing.title}"? Tutors can no longer send offers, and pending offers will be declined.` : ''}
        confirmLabel="Cancel request" cancelLabel="Keep request" onCancel={() => setClosing(null)} onConfirm={confirmClose} />
      {detail && <RequestDetailsModal request={detail.request} view={detail.view} onClose={() => setDetail(null)} />}
    </>
  )
}
