import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { CreateTutorRequestModal } from '@/features/create-tutor-request'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useFeedPosts } from '@/features/feed'
import { closeOpportunity } from '@/entities/opportunity'
import { ApplicantOffersPanel } from '@/features/request-applicants'
import { getCurrentUser } from '@/entities/user'
import { OPPORTUNITY_STATUS } from '@/shared/constants'
import { formatPreferredTimes, formatPriceRange, formatTeachingMode } from '@/shared/utils'
import { Card, Chip, ConfirmDialog, FileIcon, PageHeaderCard, PillButton, SearchIcon } from '@/shared/ui'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { RequestDetailsModal } from './RequestDetailsModal'

const STATUS_FILTERS = [
  { id: 'all', label: 'All Requests' },
  { id: OPPORTUNITY_STATUS.OPEN, label: 'Open' },
  { id: OPPORTUNITY_STATUS.MATCHED, label: 'Matched' },
  { id: OPPORTUNITY_STATUS.CLOSED, label: 'Closed' },
]

function RequestSummary({ requests }) {
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Request overview</h2>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div><dt className="text-stone-500">All requests</dt><dd className="font-semibold">{requests.length}</dd></div>
        <div><dt className="text-stone-500">Open</dt><dd className="font-semibold">{requests.filter(request => request.status === OPPORTUNITY_STATUS.OPEN).length}</dd></div>
        <div><dt className="text-stone-500">Matched</dt><dd className="font-semibold">{requests.filter(request => request.status === OPPORTUNITY_STATUS.MATCHED).length}</dd></div>
        <div><dt className="text-stone-500">Closed</dt><dd className="font-semibold">{requests.filter(request => request.status === OPPORTUNITY_STATUS.CLOSED).length}</dd></div>
      </dl>
    </Card>
  )
}

function RequestDetails({ request }) {
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Request details</h2>
      <dl className="mt-4 space-y-3 text-sm">
        <div><dt className="text-stone-500">Teaching mode</dt><dd className="font-medium text-stone-800">{formatTeachingMode(request.teachingMode)}</dd></div>
        <div><dt className="text-stone-500">Location</dt><dd className="font-medium text-stone-800">{request.location}</dd></div>
        <div><dt className="text-stone-500">Budget</dt><dd className="font-medium text-stone-800">{formatPriceRange(request.rate)}</dd></div>
        {request.preferredTimes?.length > 0 && <div><dt className="text-stone-500">Preferred schedule</dt><dd className="font-medium text-stone-800">{formatPreferredTimes(request.preferredTimes)}</dd></div>}
      </dl>
    </Card>
  )
}

export function MyRequestsPage() {
  const account = useAccountMode()
  const [searchParams, setSearchParams] = useSearchParams()
  const posts = useFeedPosts()
  const user = account.user ?? getCurrentUser()
  const [modalRequest, setModalRequest] = useState(null)
  const [closeRequest, setCloseRequest] = useState(null)
  const [detailRequest, setDetailRequest] = useState(null)
  const [applicantsRequestId, setApplicantsRequestId] = useState(null)
  const [notice, setNotice] = useState('')
  const activeStatus = searchParams.get('status') ?? 'all'
  const search = searchParams.get('search') ?? ''
  const ownedPosts = useMemo(
    () => posts.filter(post => post.request?.createdBy === user.id),
    [posts, user.id],
  )
  const requests = useMemo(() => ownedPosts
    .map(post => post.request)
    .filter(request => activeStatus === 'all' || request.status === activeStatus)
    .filter(request => `${request.title} ${request.location}`.toLowerCase().includes(search.toLowerCase().trim()))
    .sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0)), [activeStatus, ownedPosts, search])

  const setQuery = (key, value) => setSearchParams(current => {
    const next = new URLSearchParams(current)
    if (value && value !== 'all') next.set(key, value)
    else next.delete(key)
    return next
  }, { replace: true })

  const openDetail = request => setDetailRequest(request)
  const handleClose = () => {
    if (!closeRequest) return
    closeOpportunity(closeRequest.id)
    setNotice('Request closed.')
    setCloseRequest(null)
  }

  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.MY_REQUESTS} userInitials={user.initials} />

  return (
    <>
      <HomeLayout
        header={header}
        left={
          <ProfileSidebar user={user} requestCount={ownedPosts.length} />
        }
        center={
          <section className="space-y-4">
            <PageHeaderCard title="My Requests" subtitle="Manage your tutoring requests and track tutor applications.">
              <PillButton variant="solid" onClick={() => setModalRequest(undefined)}>Create Request</PillButton>
            </PageHeaderCard>
            <Card padding="compact" className="space-y-3">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
                <label className="flex h-10 min-w-0 flex-1 items-center gap-2 rounded-lg border border-stone-200 bg-white px-3 focus-within:border-primary focus-within:ring-2 focus-within:ring-primary/20">
                  <SearchIcon className="h-4 w-4 shrink-0 text-stone-500" />
                  <input
                    type="search"
                    value={search}
                    onChange={event => setQuery('search', event.target.value)}
                    placeholder="Search your requests"
                    aria-label="Search your requests"
                    className="min-w-0 flex-1 bg-transparent text-sm outline-none"
                  />
                </label>
                <span className="shrink-0 text-sm text-stone-500">{requests.length} shown</span>
              </div>
              <div className="flex flex-wrap gap-2" role="tablist" aria-label="Request status">
                {STATUS_FILTERS.map(filter => (
                  <Chip key={filter.id} selected={activeStatus === filter.id} size="sm" role="tab" aria-selected={activeStatus === filter.id} onClick={() => setQuery('status', filter.id)}>
                    {filter.label}
                  </Chip>
                ))}
              </div>
            </Card>
            {notice && <p role="status" className="rounded-lg bg-primary/5 px-4 py-3 text-sm text-primary">{notice}</p>}
            {!requests.length
              ? <Card className="flex flex-col items-center px-6 py-12 text-center">
                <span className="flex h-14 w-14 items-center justify-center rounded-full bg-primary/10 text-primary"><FileIcon className="h-7 w-7" /></span>
                <h2 className="mt-4 text-lg font-semibold">{ownedPosts.length ? 'No matching requests' : 'Create your first request'}</h2>
                <p className="mt-2 max-w-sm text-sm leading-relaxed text-stone-500">{ownedPosts.length ? 'Try another status or search term.' : 'Post your learning goals and find the right tutor for you.'}</p>
              </Card>
              : requests.map(request => {
                const post = ownedPosts.find(item => item.request.id === request.id)
                return (
                  <OpportunityCard
                    key={request.id}
                    variant="list"
                    post={post}
                    applications={[]}
                    canApply={false}
                    onOpen={() => openDetail(request)}
                    extraActions={
                      <div className="mt-3 space-y-3">
                        <div className="flex flex-wrap justify-end gap-2">
                          <PillButton
                            aria-expanded={applicantsRequestId === request.id}
                            aria-controls={`applicants-${request.id}`}
                            onClick={() => setApplicantsRequestId(current => current === request.id ? null : request.id)}
                          >{applicantsRequestId === request.id ? 'Hide applicants' : 'View applicants'}</PillButton>
                          <PillButton onClick={() => openDetail(request)}>View Details</PillButton>
                          {request.status === OPPORTUNITY_STATUS.OPEN && <PillButton onClick={() => setModalRequest(request)}>Edit Request</PillButton>}
                          {request.status === OPPORTUNITY_STATUS.OPEN && <PillButton onClick={() => setCloseRequest(request)}>Close Request</PillButton>}
                        </div>
                        {applicantsRequestId === request.id && <div id={`applicants-${request.id}`}>
                          <ApplicantOffersPanel opportunityId={request.id} opportunityTitle={request.title} />
                        </div>}
                      </div>
                    }
                  />
                )
              })}
          </section>
        }
        right={
          <div className="space-y-4">
            <RequestSummary requests={ownedPosts.map(post => post.request)} />
            {requests[0] && <RequestDetails request={requests[0]} />}
          </div>
        }
      />
      {modalRequest !== null && <CreateTutorRequestModal key={modalRequest?.id ?? 'new'} user={user} request={modalRequest} onClose={() => setModalRequest(null)} onSuccess={setNotice} />}
      {detailRequest && <RequestDetailsModal request={detailRequest} onClose={() => setDetailRequest(null)} onEdit={() => { setModalRequest(detailRequest); setDetailRequest(null) }} />}
      <ConfirmDialog open={Boolean(closeRequest)} title="Close this tutoring request?" confirmLabel="Close request" onCancel={() => setCloseRequest(null)} onConfirm={handleClose} />
    </>
  )
}
