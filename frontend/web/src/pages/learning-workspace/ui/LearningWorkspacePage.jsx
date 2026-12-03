import { MatchedPerson } from './MatchedPerson'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { useEffect, useId, useState } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { describeRequest, formatCreated, getMarketplaceLoadErrorMessage, groupRelationshipsByPerson, partnerAnchor, relationshipsAs, useMyRelationships, useOpportunity, useOpportunityOffers } from '@/entities/opportunity'
import { ProfileLink, usePublicPerson, useSessionUserId } from '@/entities/profile'
import { useSkillLookup } from '@/entities/skill'
import { getCurrentUser } from '@/entities/user'
import { ROUTES } from '@/shared/config'
import logoSrc from '@/shared/assets/logo.png'
import { APPLICATION_TOKENS, BookIcon, CalendarIcon, Card, Chip, ChevronDownIcon, GraduationCapIcon, PageHeaderCard, PillButton, StatGrid } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { useAcceptedOffers } from '../model/useAcceptedOffers'
import { MessageButton } from '@/features/start-chat'

const COPY = {
  learner: {
    title: 'My Learning', overviewTitle: 'Learning Overview', navId: NAV_IDS.MY_LEARNING, partner: 'tutor', partnerLabel: 'Tutor', people: ['tutor', 'tutors'],
    subtitle: 'Tutors you are matched with through accepted offers.',
    empty: 'When you accept a tutor’s offer on one of your requests, the tutor appears here.',
    emptyAction: { to: ROUTES.myRequests, label: 'Go to My Requests' },
    Icon: BookIcon,
  },
  tutor: {
    title: 'My Teaching', overviewTitle: 'Teaching Overview', navId: NAV_IDS.MY_TEACHING, partner: 'learner', partnerLabel: 'Learner', people: ['learner', 'learners'],
    subtitle: 'Learners who accepted your offers.',
    empty: 'When a learner accepts one of your offers, the learner appears here.',
    emptyAction: { to: ROUTES.findRequests, label: 'Find Requests' },
    Icon: GraduationCapIcon,
  },
}

// One relationship (GET /learning-relationships/mine item) with its request: the relationship's own
// opportunityId (feat/marketplace-service), else the request of its accepted offer when that offer is
// known; otherwise only what the relationship itself carries.
function RelationshipDetail({ relationship, offer, lookup }) {
  const opportunityId = relationship.opportunityId ?? offer?.opportunityId ?? null
  const request = useOpportunity(opportunityId, { enabled: Boolean(opportunityId) })
  const view = request.data ? describeRequest(request.data, lookup) : null
  return (
    <li data-relationship-id={relationship.id} className="min-w-0 border-t border-stone-100 py-3 first:border-t-0 first:pt-0 last:pb-0">
      <RequestHeading view={view} titleAs="h3" title={view ? request.data.title : opportunityId && request.isPending ? 'Loading request…' : 'Tutoring match'} status={request.data?.status} />
      <p className="mt-1 text-xs text-stone-500">Matched {formatCreated(relationship.createdAt) ?? ''}</p>
      {view && <><RequestMetadata view={view} omitEmpty /><RequestFooter compact view={view} /></>}
      {offer?.message && <p className="mt-2 whitespace-pre-wrap break-words rounded-md bg-stone-50 p-2.5 text-sm text-stone-700">{offer.message}</p>}
      {!opportunityId && <p className="mt-1 text-xs text-stone-500">The request of this match is not available from the API.</p>}
      {opportunityId && <Link to={ROUTES.opportunityDetail(opportunityId)} className="mt-2 inline-flex rounded-sm text-xs font-semibold text-primary underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">View Request</Link>}
    </li>
  )
}

// FIX-19 (default view): one card per matched request — the request, the matched person, real
// application count (learner only: GET /opportunities/{id}/offers is the owner's), and View
// Request / View Profile / Message.
function MatchCard({ relationship, role, copy, offer, lookup }) {
  const otherId = role === 'learner' ? relationship.tutorUserId : relationship.learnerUserId
  const opportunityId = relationship.opportunityId ?? offer?.opportunityId ?? null
  const request = useOpportunity(opportunityId, { enabled: Boolean(opportunityId) })
  const applications = useOpportunityOffers(opportunityId, { enabled: role === 'learner' && Boolean(opportunityId), staleTime: 60_000 })
  const person = usePublicPerson(otherId, copy.partner)
  const view = request.data ? describeRequest(request.data, lookup) : null
  const count = applications.data?.length
  return (
    <Card as="article" padding="compact" className="min-w-0">
      <div data-relationship-id={relationship.id} className="min-w-0">
        <RequestHeading view={view} title={view ? request.data.title : opportunityId && request.isPending ? 'Loading request…' : 'Tutoring match'} status={request.data?.status} />
        <p className="mt-1 text-xs text-stone-500">Matched {formatCreated(relationship.createdAt) ?? ''}{typeof count === 'number' ? ` · ${count} ${count === 1 ? 'application' : 'applications'}` : ''}</p>
        <div className="mt-2"><MatchedPerson person={person} userId={otherId} label={copy.partnerLabel} /></div>
        {view && <RequestMetadata view={view} omitEmpty />}
        {!opportunityId && <p className="mt-2 text-xs text-stone-500">The request of this match is not available from the API.</p>}
        <RequestFooter compact view={view}>
          {opportunityId && <Link to={ROUTES.opportunityDetail(opportunityId)} className={getPillButtonClassName({ variant: 'solid' })}>View Request</Link>}
          <ProfileLink userId={otherId} kind={copy.partner} />
          <MessageButton peerUserId={otherId} />
        </RequestFooter>
      </div>
    </Card>
  )
}

// Matched requests shown when a card is opened; the rest stay behind "View All".
export const RECENT_MATCHES_SHOWN = 3
const matchedRequestsLabel = count => `${count} matched ${count === 1 ? 'request' : 'requests'}`

function PartnerCard({ group, copy, offers, lookup, highlighted }) {
  const person = usePublicPerson(group.otherId, copy.partner)
  const [open, setOpen] = useState(highlighted)
  const [showAll, setShowAll] = useState(false)
  const shown = showAll ? group.relationships : group.relationships.slice(0, RECENT_MATCHES_SHOWN)
  const hiddenCount = group.relationships.length - shown.length
  const detailsId = `${partnerAnchor(group.otherId)}-matches`
  return (
    // Same 1px stone border open or closed, and when opened from a link (#person-…): that card is
    // opened and scrolled into view, never outlined. Keyboard focus shows on the controls inside.
    <Card as="article" padding="compact" className="min-w-0 scroll-mt-24">
      <div id={partnerAnchor(group.otherId)} data-person-id={group.otherId} className="min-w-0">
        <MatchedPerson person={person} userId={group.otherId} label={copy.partnerLabel} size="md"
          secondary={<>Last matched {formatCreated(group.latest) ?? ''} · <span className="font-medium text-stone-700">{matchedRequestsLabel(group.count)}</span></>} />
        {/* Actions sit below the person so the name and details keep the full card width. View Profile
            is always offered: whether the profile can be shown is decided by the Profile Service on
            that page (it answers 404 until the profile is published, BE-034). */}
        <div className="mt-3 flex flex-wrap gap-2 min-[480px]:pl-16">
          <ProfileLink userId={group.otherId} kind={copy.partner} />
          <MessageButton peerUserId={group.otherId} />
          <PillButton onClick={() => setOpen(value => !value)} aria-expanded={open} aria-controls={detailsId}>
            <span className="inline-flex items-center gap-1">{open ? 'Hide Matched Requests' : 'View Matched Requests'}<ChevronDownIcon className={`h-4 w-4 transition-transform ${open ? 'rotate-180' : ''}`} /></span>
          </PillButton>
        </div>
      </div>
      {open && (
        <div id={detailsId} className="mt-3 border-t border-stone-100 pt-3">
          <ul aria-label="Matched Requests" className="space-y-2">
            {shown.map(relationship => (
              <RelationshipDetail key={relationship.id} relationship={relationship} offer={offers.byId.get(relationship.acceptedOfferId)} lookup={lookup} />
            ))}
          </ul>
          {group.relationships.length > RECENT_MATCHES_SHOWN && (
            <button type="button" onClick={() => setShowAll(value => !value)} aria-expanded={showAll} className="mt-3 rounded-sm text-sm font-semibold text-primary underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
              {showAll ? 'Show recent only' : `View All (${hiddenCount} more)`}
            </button>
          )}
        </div>
      )}
    </Card>
  )
}

// Right-rail summary shared by My Learning and My Teaching: two balanced stat tiles (people,
// matched requests — never lessons) and the latest match below a light divider. Same real data.
function Overview({ groups, total, copy }) {
  const people = copy.people[1][0].toUpperCase() + copy.people[1].slice(1)
  return (
    <Card as="section" padding="compact">
      <h2 className="text-base font-semibold text-stone-900">{copy.overviewTitle}</h2>
      <div className="mt-3"><StatGrid items={[{ label: people, value: groups.length }, { label: 'Matched Requests', value: total }]} /></div>
      {groups[0] && (
        <p className="mt-3 flex min-w-0 flex-wrap items-center gap-x-1.5 gap-y-0.5 border-t border-stone-100 pt-3 text-sm">
          <CalendarIcon className="h-4 w-4 shrink-0 text-stone-400" />
          <span className="text-stone-500">Latest match</span>
          <span className="font-semibold text-stone-900">{formatCreated(groups[0].latest) ?? ''}</span>
        </p>
      )}
    </Card>
  )
}

function StateCard({ title, text, role, action, Icon }) {
  return (
    <Card padding="compact" className="text-center">
      <span className="mx-auto inline-flex h-9 w-9 items-center justify-center rounded-lg bg-primary/10 text-primary"><Icon className="h-7 w-7" /></span>
      <h2 className="mt-2 text-base font-semibold" role={role}>{title}</h2>
      <p className="mx-auto mt-1 max-w-md text-sm leading-relaxed text-stone-500">{text}</p>
      {action && <div className="mt-3">{action}</div>}
    </Card>
  )
}

// Both roles share the same presentation. By Request remains default; grouped matches retain
// their newest-first expansion and hash links. Counts are matched requests, never lessons.
// Message configuration and authorization stay with MessageButton.
export function LearningWorkspacePage({ role }) {
  const viewId = useId()
  const copy = COPY[role]
  const account = useAccountMode()
  const user = account.user ?? getCurrentUser()
  const relationships = useMyRelationships()
  const offers = useAcceptedOffers(role)
  const lookup = useSkillLookup()
  const { hash } = useLocation()
  // Only the matches where the signed-in user has this page's role (FIX-13).
  const mine = relationshipsAs(relationships.data, role, useSessionUserId())
  const groups = groupRelationshipsByPerson(mine, role)
  const total = mine.length
  const focus = hash.startsWith('#person-') ? hash.slice(1) : null
  // FIX-19: by matched request (default) or grouped by person (?view=people; links to a person open it).
  const [params, setParams] = useSearchParams()
  const byPerson = params.get('view') === 'people' || Boolean(focus)
  const setView = people => setParams(current => { const next = new URLSearchParams(current); if (people) next.set('view', 'people'); else next.delete('view'); return next }, { replace: true })
  const ready = relationships.isSuccess

  useEffect(() => {
    if (focus && ready) document.getElementById(focus)?.scrollIntoView({ block: 'center' })
  }, [focus, ready])

  let content
  if (relationships.isPending) {
    content = <div role="status" aria-label="Loading matches" className="space-y-4">{[0, 1].map(item => <Card key={item} padding="compact"><div className="h-16 animate-pulse rounded-lg bg-stone-100" /></Card>)}</div>
  } else if (relationships.isError) {
    content = <StateCard role="alert" Icon={copy.Icon} title="Couldn’t load your matches" text={getMarketplaceLoadErrorMessage(relationships.error, 'relationships')}
      action={<PillButton variant="solid" onClick={() => relationships.refetch()} disabled={relationships.isFetching}>{relationships.isFetching ? 'Retrying…' : 'Try again'}</PillButton>} />
  } else if (!groups.length) {
    content = <StateCard Icon={copy.Icon} title={`No ${copy.people[1]} yet`} text={copy.empty}
      action={<Link to={copy.emptyAction.to} className={getPillButtonClassName({ variant: "solid" })}>{copy.emptyAction.label}</Link>} />
  } else {
    const byDate = [...mine].sort((a, b) => String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? '')))
    content = <>
      <div role="tablist" aria-label="View matches" className={APPLICATION_TOKENS.tabBar} onKeyDown={handleTabKeyDown}>
        <Chip role="tab" id={`${viewId}-requests`} aria-controls={`${viewId}-panel`} tabIndex={byPerson ? -1 : 0} size="sm" tone="application" showSelectedIcon={false} selected={!byPerson} aria-selected={!byPerson} onClick={() => setView(false)}>By Request ({total})</Chip>
        <Chip role="tab" id={`${viewId}-people`} aria-controls={`${viewId}-panel`} tabIndex={byPerson ? 0 : -1} size="sm" tone="application" showSelectedIcon={false} selected={byPerson} aria-selected={byPerson} onClick={() => setView(true)}>By {copy.partnerLabel} ({groups.length})</Chip>
      </div>
      <div id={`${viewId}-panel`} role="tabpanel" aria-labelledby={`${viewId}-${byPerson ? 'people' : 'requests'}`} className="page-stack">
        {byPerson
          ? groups.map(group => <PartnerCard key={group.otherId} group={group} copy={copy} offers={offers} lookup={lookup} highlighted={focus === partnerAnchor(group.otherId)} />)
          : byDate.map(relationship => <MatchCard key={relationship.id} relationship={relationship} role={role} copy={copy} offer={offers.byId.get(relationship.acceptedOfferId)} lookup={lookup} />)}
      </div>
    </>
  }

  return (
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} activeId={copy.navId} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} />}
      center={
        <section className="page-stack" aria-label={copy.title}>
          <PageHeaderCard title={copy.title} subtitle={copy.subtitle} />
          {content}
        </section>
      }
      right={ready && groups.length ? <Overview groups={groups} total={total} copy={copy} /> : null}
    />
  )
}
