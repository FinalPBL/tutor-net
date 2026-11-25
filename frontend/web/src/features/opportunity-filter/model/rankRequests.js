import { getApplication, getProfileMatch } from '@/entities/opportunity'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'

const MATCH_PRIORITY = Object.freeze({ AVAILABLE: 0, PENDING: 1, OTHER: 2 })

export function getVisibleRequests(posts, applications, { showMyApplications = true, includeClosed = false } = {}) {
  return posts.filter(post => {
    const request = post.request ?? post
    const offer = getApplication(request.id, applications)
    if (offer) return showMyApplications
    return request.status === OPPORTUNITY_STATUS.OPEN || includeClosed
  })
}

export function rankRequests(posts, applications, tutorProfile) {
  const ranked = posts.map(post => {
    const request = post.request ?? post
    const offer = getApplication(request.id, applications)
    const priority = !offer && request.status === OPPORTUNITY_STATUS.OPEN
      ? MATCH_PRIORITY.AVAILABLE : offer?.status === OFFER_STATUS.PENDING ? MATCH_PRIORITY.PENDING : MATCH_PRIORITY.OTHER
    return { post, priority, score: priority === MATCH_PRIORITY.AVAILABLE ? getProfileMatch(request, tutorProfile).matchedCount : 0 }
  })
  return ranked.sort((a, b) => a.priority - b.priority || b.score - a.score).map(item => item.post)
}
