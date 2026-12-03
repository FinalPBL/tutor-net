import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { describeRequest, formatCreated, getMarketplaceLoadErrorMessage, groupRelationshipsByPerson, partnerAnchor, relationshipsAs, useMyRelationships, useOpportunity } from '@/entities/opportunity'
import { personDisplayName, ProfileLink, usePublicPerson, useSessionUserId } from '@/entities/profile'
import { useSkillLookup } from '@/entities/skill'
import { getCurrentUser } from '@/entities/user'
import { ROUTES } from '@/shared/config'
import logoSrc from '@/shared/assets/logo.png'
import { Avatar, BookIcon, CalendarIcon, Card, ChevronDownIcon, FileIcon, GraduationCapIcon, PageHeaderCard, PillButton, UsersIcon } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { useAcceptedOffers } from '../model/useAcceptedOffers'

const COPY = {
  learner: {
    title: 'My Learning', overviewTitle: 'Learning Overview', PeopleIcon: GraduationCapIcon, navId: NAV_IDS.MY_LEARNING, partner: 'tutor', partnerLabel: 'Tutor', people: ['tutor', 'tutors'],
    subtitle: 'Tutors you are matched with through accepted offers.',
    empty: 'When you accept a tutor’s offer on one of your requests, the tutor appears here.',
    emptyAction: { to: ROUTES.myRequests, label: 'Go to My Requests' },
    Icon: BookIcon,
  },
  tutor: {
    title: 'My Teaching', overviewTitle: 'Teaching Overview', PeopleIcon: UsersIcon, navId: NAV_IDS.MY_TEACHING, partner: 'learner', partnerLabel: 'Learner', people: ['learner', 'learners'],
    subtitle: 'Learners who accepted your offers.',
    empty: 'When a learner accepts one of your offers, the learner appears here.',
    emptyAction: { to: ROUTES.findRequests, label: 'Find Requests' },
    Icon: GraduationCapIcon,
  },
}

// One relationship (GET /learning-relationships/mine item) with the request of its accepted offer,
// when an offer with that id is known; otherwise only what the relationship itself carries.
function RelationshipDetail({ relationship, offer, lookup }) {
  const request = useOpportunity(offer?.opportunityId, { enabled: Boolean(offer?.opportunityId) })
  const view = request.data ? describeRequest(request.data, lookup) : null
  return (
    <li data-relationship-id={relationship.id} className="rounded-lg border border-stone-200 bg-white p-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="text-sm font-semibold text-stone-900">
          {view ? formatOpportunityTitle(request.data.title) : offer && request.isPending ? 'Loading request…' : 'Tutoring match'}
        </p>
        <p className="text-xs text-stone-500">Matched {formatCreated(relationship.createdAt) ?? ''}</p>
      </div>
      {view && (
        <dl className="mt-2 grid gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
          {[['Subject', view.subject.label], ['Grade', view.grade.label], ['Fee', view.fee]].filter(([, value]) => value).map(([label, value]) => (
            <div key={label} className="flex gap-2"><dt className="text-stone-500">{label}</dt><dd className="min-w-0 break-words text-stone-800">{value}</dd></div>
          ))}
        </dl>
      )}
      {offer?.message && <p className="mt-2 whitespace-pre-wrap break-words rounded-md bg-stone-50 p-2.5 text-sm text-stone-700">{offer.message}</p>}
      {!offer && <p className="mt-1 text-xs text-stone-500">The request of this match is not available from the API.</p>}
      {offer?.opportunityId && <Link to={ROUTES.opportunityDetail(offer.opportunityId)} className="mt-2 inline-flex rounded-sm text-xs font-semibold text-primary underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">View Request</Link>}
    </li>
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
  const name = personDisplayName(person, copy.partnerLabel)
  const detailsId = `${partnerAnchor(group.otherId)}-matches`
  return (
    // Same 1px stone border open or closed, and when opened from a link (#person-…): that card is
    // opened and scrolled into view, never outlined. Keyboard focus shows on the controls inside.
    <Card as="article" padding="compact" className="min-w-0 scroll-mt-24">
      <div id={partnerAnchor(group.otherId)} data-person-id={group.otherId} className="min-w-0">
        <div className="flex min-w-0 items-start gap-4">
          <Avatar name={person.name ?? ''} userId={group.otherId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="md" />
          <div className="min-w-0 flex-1">
            <p className={`break-words text-base font-semibold leading-snug ${person.name ? 'text-stone-900' : 'text-stone-500'}`} title={person.name ?? undefined}>{name}</p>
            <p className="text-sm text-stone-500">
              {copy.partnerLabel} · last matched {formatCreated(group.latest) ?? ''} · <span className="font-medium text-stone-700">{matchedRequestsLabel(group.count)}</span>
            </p>
            {person.failed && <button type="button" onClick={person.retry} className="mt-1 rounded-sm text-xs font-semibold text-primary underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">Try again</button>}
          </div>
        </div>
        {/* Actions sit below the person so the name and details keep the full card width. View Profile
            is always offered: whether the profile can be shown is decided by the Profile Service on
            that page (it answers 404 until the profile is published, BE-034). */}
        <div className="mt-3 flex flex-wrap gap-2 min-[480px]:pl-16">
          <ProfileLink userId={group.otherId} kind={copy.partner} />
          <PillButton onClick={() => setOpen(value => !value)} aria-expanded={open} aria-controls={detailsId}>
            <span className="inline-flex items-center gap-1">{open ? 'Hide Matched Requests' : 'View Matched Requests'}<ChevronDownIcon className={`h-4 w-4 transition-transform ${open ? 'rotate-180' : ''}`} /></span>
          </PillButton>
        </div>
      </div>
      {open && (
        <div id={detailsId} className="mt-4 border-t border-stone-100 pt-4">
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
function OverviewStat({ Icon, label, value }) {
  return (
    // Icon on its own line and labels wrapping only between words, so a narrow rail (1024 px) never
    // splits a word; the value sits at the bottom so both tiles line up whatever the label length.
    <div className="flex min-w-0 flex-col justify-between gap-2 rounded-lg border border-stone-200 p-3">
      <dt className="flex min-w-0 flex-col gap-1 text-xs font-medium leading-tight text-stone-500">
        <Icon className="h-4 w-4 shrink-0 text-primary" />
        <span className="min-w-0 hyphens-none">{label}</span>
      </dt>
      <dd className="text-2xl font-semibold leading-none tabular-nums text-primary">{value}</dd>
    </div>
  )
}

function Overview({ groups, total, copy }) {
  const people = copy.people[1][0].toUpperCase() + copy.people[1].slice(1)
  return (
    <Card as="section" padding="compact">
      <h2 className="text-base font-semibold text-stone-900">{copy.overviewTitle}</h2>
      <dl className="mt-3 grid grid-cols-2 gap-2">
        <OverviewStat Icon={copy.PeopleIcon} label={people} value={groups.length} />
        <OverviewStat Icon={FileIcon} label="Matched Requests" value={total} />
      </dl>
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
    <Card className="flex flex-col items-center px-6 py-12 text-center">
      <span className="flex h-14 w-14 items-center justify-center rounded-full bg-primary/10 text-primary"><Icon className="h-7 w-7" /></span>
      <h2 className="mt-4 text-lg font-semibold" role={role}>{title}</h2>
      <p className="mt-2 max-w-sm text-sm leading-relaxed text-stone-500">{text}</p>
      {action && <div className="mt-4">{action}</div>}
    </Card>
  )
}

// My Learning (learner) and My Teaching (tutor): GET /learning-relationships/mine, one card per
// tutor/learner with every match kept inside it (the newest RECENT_MATCHES_SHOWN first, the rest
// behind "View All"). A count is of matched requests, never of lessons or sessions. No schedule, sessions, chat or reviews: none of
// those APIs is available yet.
export function LearningWorkspacePage({ role }) {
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
      action={<Link to={copy.emptyAction.to} className="inline-flex rounded-full bg-primary px-4 py-1.5 text-sm font-semibold text-white hover:bg-primary-dark">{copy.emptyAction.label}</Link>} />
  } else {
    content = <div className="space-y-3">{groups.map(group => (
      <PartnerCard key={group.otherId} group={group} copy={copy} offers={offers} lookup={lookup} highlighted={focus === partnerAnchor(group.otherId)} />
    ))}</div>
  }

  return (
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} activeId={copy.navId} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} showConnections={false} />}
      center={
        <section className="space-y-4" aria-label={copy.title}>
          <PageHeaderCard title={copy.title} subtitle={copy.subtitle} />
          {content}
        </section>
      }
      right={ready && groups.length ? <Overview groups={groups} total={total} copy={copy} /> : null}
    />
  )
}
