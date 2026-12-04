import { OFFER_STATUS, ROLES } from '@/shared/constants'

// Calendar grouping uses Vietnam dates, independent of the device timezone.
// THIS WEEK means the current calendar week, starting Monday.
function calendarDay(value) {
  const parts = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: 'numeric', day: 'numeric' }).formatToParts(new Date(value))
  const part = type => Number(parts.find(item => item.type === type).value)
  return Date.UTC(part('year'), part('month') - 1, part('day'))
}
export function groupNotifications(items, now = new Date()) {
  const today = calendarDay(now)
  const weekStart = today - ((new Date(today).getUTCDay() + 6) % 7) * 86400000
  const groups = { TODAY: [], YESTERDAY: [], 'THIS WEEK': [], OLDER: [] }
  for (const item of items) {
    const date = calendarDay(item.createdAt)
    const label = date >= today ? 'TODAY' : date === today - 86400000 ? 'YESTERDAY' : date >= weekStart ? 'THIS WEEK' : 'OLDER'
    groups[label].push(item)
  }
  return Object.entries(groups).filter(([, notifications]) => notifications.length)
}

// Only expose actions supported by live local domain data and existing routes.
export function presentNotification(item, { user, people, posts, applications, conversations }) {
  if (item.remote) {
    return {
      remote: true,
      actor: { id: item.actorUserId ?? 'system', name: item.title || 'TutorNET notification', initials: 'TN' },
      text: item.body || item.title || 'You have a new notification.',
      action: null,
    }
  }
  if (item.recipientUserId !== user.id) return null
  const actor = people.find(person => person.id === item.actorUserId)
  if (!actor) return null
  if (item.type === 'APPLICATION_ACCEPTED' && user.roles.includes(ROLES.TUTOR)) {
    const post = posts.find(post => post.request?.id === item.relatedEntityId && post.author.id === actor.id)
    const offer = applications.find(offer => offer.opportunityId === item.relatedEntityId && offer.status === OFFER_STATUS.ACCEPTED)
    if (!post || !offer) return null
    return { actor, text: `Your application for ${post.request.title} was accepted by ${actor.name}.`, post, action: 'View request', canMessage: post.request.status === 'MATCHED' }
  }
  if (item.type === 'NEW_MESSAGE') {
    const conversation = conversations.find(conversation => conversation.id === item.relatedEntityId && conversation.participantId === actor.id)
    if (!conversation) return null
    return { actor, text: `${actor.name} sent you a message.`, conversation, action: 'Open conversation' }
  }
  return null
}
