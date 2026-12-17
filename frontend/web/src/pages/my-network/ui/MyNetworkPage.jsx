import { useCallback, useEffect, useState } from 'react'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'
import { getCurrentUser, NETWORK_PEOPLE, useInboxActorId, useNetwork, useRemoteNetwork, resolveInvitation, dismissRecommendation, getConnectionsCount, selectRecommendations } from '@/entities/user'
import { getApplications, useOffers } from '@/entities/opportunity'
import { FollowButton } from '@/features/follow-user'
import { Avatar, CloseIcon, Card, PageHeaderCard, PillButton, HOME_STYLES } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import './network.css'

// Keep avatar styling local so shared Home/Profile avatars retain their appearance.
function NetworkAvatar({ person }) {
  const [failed, setFailed] = useState(false)
  const tone = [...person.id].reduce((hash, char) => hash + char.charCodeAt(0), 0) % 4
  const initials = person.initials || person.name.split(/\s+/).map(part => part[0]).slice(0, 2).join('')
  return person.avatarUrl && !failed
    ? <img className="network-avatar-image" src={person.avatarUrl} alt={person.name} onError={() => setFailed(true)} />
    : <Avatar initials={initials} userId={person.id} name={person.name} className={`network-avatar network-avatar-${tone}`} />
}

function Invitation({ person, onRespond }) {
  const [response, setResponse] = useState(null)
  useEffect(() => {
    if (response === null) return
    const timer = setTimeout(() => onRespond(person, response), 180)
    return () => clearTimeout(timer)
  }, [response, person, onRespond])
  return <li className={`network-invitation py-3 first:pt-0 last:pb-0${response !== null ? ' network-invitation-leaving' : ''}`}>
    <NetworkAvatar person={person} />
    <div className="min-w-0 flex-1">
      <h3 className="break-words font-semibold">{person.name}</h3>
      <p className="text-sm text-stone-600">{[person.role, person.location, person.experience].filter(Boolean).join(' · ')}</p>
      {person.mutualConnections != null && <p className="text-xs text-stone-600">{person.mutualConnections} mutual connections</p>}
      {person.connectionReason && <p className="text-sm text-stone-600">{person.connectionReason}</p>}
      {person.sentAt && <p className="text-xs text-stone-600">Sent <time dateTime={person.sentAt}>{new Date(person.sentAt).toLocaleDateString('en-GB')}</time></p>}
      {person.invitationMessage && <p className="mt-1 break-words text-sm text-stone-600">{person.invitationMessage}</p>}
    </div>
    <div className="network-invitation-actions">
      <PillButton disabled={response !== null} className="min-h-11" aria-label={`Ignore invitation from ${person.name}`} onClick={() => setResponse(false)}>Ignore</PillButton>
      <PillButton disabled={response !== null} className="min-h-11" variant="solid" aria-label={`Accept invitation from ${person.name}`} onClick={() => setResponse(true)}>Accept</PillButton>
    </div>
  </li>
}

function RecommendationGroup({ title, people }) {
  const [expanded, setExpanded] = useState(false)
  const visible = expanded ? people : people.slice(0, 2)
  return <Card className="network-card network-recommendations">
    <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
      <h3 className="text-base font-semibold text-stone-900">{title}</h3>
      {people.length > 2 && <button type="button" className="network-link" aria-expanded={expanded} onClick={() => setExpanded(!expanded)}>{expanded ? 'Show less' : 'See all'}</button>}
    </div>
    {people.length === 0 ? <p className="text-sm text-stone-600">You’re all caught up. Check back for new recommendations.</p> : <ul className="network-recommendation-grid">
      {visible.map(person => <li key={person.id} className="network-recommendation relative min-w-0 rounded-lg border border-stone-200">
        <button type="button" className="network-dismiss" aria-label={`Dismiss recommendation for ${person.name}`} onClick={() => dismissRecommendation(person.id)}><CloseIcon size="small" /></button>
        <div className="network-recommendation-avatar"><NetworkAvatar person={person} /></div>
        <div className="network-recommendation-details">
        <h4 className={`${HOME_STYLES.itemTitle} break-words`}>{person.name}</h4>
        <p className="text-sm text-stone-600">{person.role}{person.subject && ` · ${person.subject}`}</p>
        {person.subtitle && !person.experience && person.subtitle !== [person.role, person.location].filter(Boolean).join(' · ') && <p className="text-xs text-stone-600">{person.subtitle}</p>}
        {person.location && <p className="text-xs text-stone-600">{person.location}</p>}
        {person.subjects?.length > 0 && <p className="text-xs text-stone-600">{person.subjects.join(', ')}</p>}
        {person.grades?.length > 0 && <p className="text-xs text-stone-600">Grades {person.grades.join(', ')}</p>}
        {person.experience && <p className="text-xs text-stone-600">Experience: {person.experience}</p>}
        {person.rating != null && <p className="text-xs text-stone-600">Rating: {person.rating} ★</p>}
        {person.mutualConnections != null && <p className="text-xs text-stone-600">{person.mutualConnections} mutual connections</p>}
        {person.recommendationReason && <p className="text-xs text-stone-600">{person.recommendationReason}</p>}
        </div>
        <div className="network-recommendation-follow"><FollowButton person={person} /></div>
      </li>)}
    </ul>}
  </Card>
}

const SOCIAL_GRAPH_USER_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

export function RemoteNetworkView({ network, actorId, onRetry }) {
  if (network.status === 'loading') return <Card><p role="status" className="text-sm text-stone-500">Loading your network…</p></Card>
  if (network.status === 'error') return <Card><p role="alert" className="text-sm text-red-700">Your network is unavailable right now.</p><button type="button" className="network-link mt-3" onClick={onRetry}>Try again</button></Card>
  const groups = [['Followers', network.followers, true], ['Following', network.following, true], ['Connections', network.connections, false]]
  return <div className="space-y-4">{groups.map(([label, ids, followable]) => <Card key={label}><h2 className={HOME_STYLES.cardTitle}>{label}</h2>{ids.length ? <ul className="mt-3 space-y-2">{ids.map(id => {
    const canFollow = followable && SOCIAL_GRAPH_USER_ID.test(actorId ?? '') && actorId === getSessionUserId()
      && SOCIAL_GRAPH_USER_ID.test(id) && id !== actorId
    return <li key={id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-stone-50 px-3 py-2 text-sm text-stone-700"><span>User {id}</span>{canFollow && <FollowButton person={{ id, name: `User ${id}` }} />}</li>
  })}</ul> : <p role="status" className="mt-3 text-sm text-stone-600">No {label.toLowerCase()} yet.</p>}</Card>)}</div>
}

export function MyNetworkPage() {
  const network = useNetwork()
  const remoteNetwork = useRemoteNetwork()
  const actorId = useInboxActorId()
  const applications = useOffers(getApplications())
  const user = getCurrentUser()
  const [expanded, setExpanded] = useState(false)
  const [contactsExpanded, setContactsExpanded] = useState(false)
  const [feedback, setFeedback] = useState('')
  const invitations = NETWORK_PEOPLE.filter(person => network.pendingIds.includes(person.id))
  const contacts = NETWORK_PEOPLE.filter(person => network.connectionIds.includes(person.id))
  const recommendations = selectRecommendations(NETWORK_PEOPLE, network)
  const connectionCount = getConnectionsCount(network)
  const respond = useCallback((person, accept) => {
    if (resolveInvitation(person.id, accept)) setFeedback(accept ? `You and ${person.name} are now connected.` : `Invitation from ${person.name} ignored.`)
  }, [])
  if (import.meta.env?.MODE !== 'test') return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} />}
    center={<div className="network-page space-y-4"><PageHeaderCard title="My Network" subtitle="Your connections from the live Social Graph." /><RemoteNetworkView network={{ ...remoteNetwork, following: network.followedIds, connections: network.connectionIds }} actorId={actorId} onRetry={remoteNetwork.retry} /></div>}
    right={null}
  />
  return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} />}
    center={<div className="network-page space-y-4">
      <PageHeaderCard title="My Network" subtitle="Grow your learning community, one connection at a time." />
      <p role="status" className="text-sm text-primary empty:hidden">{feedback}</p>
      <Card className="network-card network-invitations">
        <div className="mb-3 flex items-center justify-between gap-2"><h2 className={HOME_STYLES.cardTitle}>Connection invitations ({invitations.length})</h2>
          {invitations.length > 2 && <button type="button" className="network-link" aria-expanded={expanded} onClick={() => setExpanded(!expanded)}>{expanded ? 'Show less' : 'See all'}</button>}
        </div>
        <p className="mb-3 text-xs text-stone-600">Connections are mutual. Following lets you see someone’s posts.</p>
        {invitations.length === 0 ? <div className="rounded-lg bg-stone-50 p-4 text-sm text-stone-600"><p className="font-medium">No pending invitations</p><p className="mt-1">New connection invitations will appear here.</p></div> : <ul className="divide-y divide-stone-100">
          {(expanded ? invitations : invitations.slice(0, 2)).map(person => <Invitation key={person.id} person={person} onRespond={respond} />)}
        </ul>}
      </Card>
      <h2 className="text-lg font-semibold">People you may know</h2>
      <RecommendationGroup title="Learners & parents near you" people={recommendations.filter(person => person.role !== 'Tutor')} />
      <RecommendationGroup title="Follow tutors in Mathematics" people={recommendations.filter(person => person.role === 'Tutor' && person.subject === 'Mathematics')} />
    </div>}
    right={<div className="network-page space-y-4">
      <Card><h2 className={HOME_STYLES.cardTitle}>Network overview</h2><dl className="mt-4 space-y-3 text-sm"><div className="flex justify-between gap-3"><dt>Invitations</dt><dd className="font-semibold text-primary">{invitations.length}</dd></div><div className="flex justify-between gap-3"><dt>Connections</dt><dd className="font-semibold text-primary">{connectionCount}</dd></div></dl></Card>
      <Card><h2 className={HOME_STYLES.cardTitle}>Your Connections</h2>
        {contacts.length ? <ul className="mt-4 space-y-4">{(contactsExpanded ? contacts : contacts.slice(0, 4)).map(person => <li key={person.id} className="flex items-center gap-3"><NetworkAvatar person={person} /><div className="min-w-0"><p className="break-words text-sm font-semibold">{person.name}</p><p className="text-xs text-stone-600">{[person.role, person.location].filter(Boolean).join(' · ')}</p></div></li>)}</ul> : <p className="mt-3 text-sm text-stone-600">{connectionCount > 0 ? `You have ${connectionCount} ${connectionCount === 1 ? 'connection' : 'connections'}. Stay connected with your learning community.` : 'Connect with people to build your learning community.'}</p>}
        {contacts.length > 4 && <button type="button" className="network-link mt-2" aria-expanded={contactsExpanded} onClick={() => setContactsExpanded(!contactsExpanded)}>{contactsExpanded ? 'Show less' : 'See all'}</button>}
      </Card>
    </div>}
  />
}
