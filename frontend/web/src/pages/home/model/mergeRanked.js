// Ranked posts keep their order; tutoring requests (newest first) are slotted in by time between
// them, so adding requests never re-orders the ranking.
export function mergeRanked(posts, requests) {
  const out = []
  let r = 0
  for (const post of posts) {
    while (r < requests.length && requests[r].createdAt >= post.createdAt) out.push(requests[r++])
    out.push(post)
  }
  return out.concat(requests.slice(r))
}
