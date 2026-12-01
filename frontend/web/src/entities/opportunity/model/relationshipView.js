// Learning relationships (GET /learning-relationships/mine) grouped by the other person: the tutor
// for a learner, the learner for a tutor. Display grouping only — every relationship is kept, newest
// first, inside its group; groups are ordered by their newest match.
const newestFirst = (a, b) => String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? ''))

export const relationshipPartnerId = (relationship, role) => (role === 'tutor' ? relationship.learnerUserId : relationship.tutorUserId)

export function groupRelationshipsByPerson(relationships, role) {
  const groups = new Map()
  for (const relationship of [...(relationships ?? [])].sort(newestFirst)) {
    const otherId = relationshipPartnerId(relationship, role)
    if (!groups.has(otherId)) groups.set(otherId, { otherId, relationships: [] })
    groups.get(otherId).relationships.push(relationship)
  }
  return [...groups.values()].map(group => ({ ...group, count: group.relationships.length, latest: group.relationships[0].createdAt ?? null }))
}

// Anchor of one tutor/learner on My Learning / My Teaching (`/my-learning#person-<id>`).
export const partnerAnchor = userId => `person-${userId}`
