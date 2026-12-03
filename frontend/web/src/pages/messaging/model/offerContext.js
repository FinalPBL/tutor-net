// Tutoring Offer Context for one conversation, read from Marketplace (no chat message is created):
// the viewer's own learning relationships with this peer (GET /learning-relationships/mine returns
// only the caller's), newest first. Each names its request and the exact accepted offer, so several
// matched requests between the same two people never mix their offers.
export function matchedContexts(relationships, me, peerUserId) {
  if (!me || !peerUserId) return []
  return (relationships ?? [])
    .filter(item => item?.opportunityId && item.acceptedOfferId && (
      (item.learnerUserId === me && item.tutorUserId === peerUserId) || (item.tutorUserId === me && item.learnerUserId === peerUserId)))
    .map(item => ({ ...item, viewerRole: item.learnerUserId === me ? 'learner' : 'tutor' }))
    .sort((a, b) => (Date.parse(b.createdAt ?? '') || 0) - (Date.parse(a.createdAt ?? '') || 0))
}

// The accepted offer of one match: by id only, from the list the viewer may read (the learner reads
// the request's offers as its owner, the tutor reads their own offers).
export const acceptedOffer = (offers, match) => (offers ?? []).find(offer => offer.id === match.acceptedOfferId && offer.opportunityId === match.opportunityId) ?? null
