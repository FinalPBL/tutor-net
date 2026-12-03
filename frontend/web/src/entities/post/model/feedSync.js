// Feed auto-refresh without moving anything on screen (no WebSocket in the Backend, so the Home
// polls). A poll result is merged into what is shown:
// - posts already shown keep their place; their counts and follow state take the server's value;
// - a post the poll no longer returns stays (the ranking may have pushed it to a later page); its
//   detail is read again, and a deleted post then shows as removed on its card;
// - posts that are new at the top are held in `incoming` until the reader asks to see them;
// - a post, comment or author the viewer changed a moment ago keeps the local value for
//   LOCAL_GRACE_MS, so a poll that answers before the Feed projection caught up never undoes an
//   optimistic like, comment or follow.
export const FEED_POLL_MS = 5_000
export const LOCAL_GRACE_MS = 6_000

const touched = new Map()
export function markLocal(kind, id, now = Date.now()) {
  if (id) touched.set(`${kind}:${id}`, now + LOCAL_GRACE_MS)
}
export function isLocal(kind, id, now = Date.now()) {
  const until = touched.get(`${kind}:${id}`)
  if (until === undefined) return false
  if (until > now) return true
  touched.delete(`${kind}:${id}`)
  return false
}
export const resetLocalMarks = () => touched.clear()

// setQueryData also goes through a query's structuralSharing: writes made here (optimistic
// changes, rollbacks, deletes, showing held posts) run inside asLocalWrite and are stored as is.
let localWrites = 0
export function asLocalWrite(write) {
  localWrites++
  try { return write() } finally { localWrites-- }
}
export const pollMerge = merge => (old, next) => (localWrites ? next : merge(old, next))

const sameEngagement = (a, b) => a?.likes === b?.likes && a?.comments === b?.comments

// old/next: { pages: [{ items: [{ id, post }], nextCursor, hasMore }], pageParams, incoming? }.
// Returns { data, changed }: `changed` are post ids whose detail entry should be read again: the
// counts changed on the server (exact count and the viewer's like state), or the poll did not
// return the post (deleted, or ranked further down).
export function mergeFeedPoll(old, next, { local = isLocal } = {}) {
  if (!old?.pages?.length || !next?.pages?.length) return { data: next, changed: [] }
  const fresh = new Map()
  next.pages.forEach(p => p.items.forEach(item => fresh.set(item.post.id, item)))
  const changed = []
  const update = item => {
    const latest = fresh.get(item.post.id)
    if (!latest) {
      if (!local('missing', item.post.id)) { markLocal('missing', item.post.id); changed.push(item.post.id) }
      return item
    }
    const mine = local('post', item.post.id)
    const followMine = local('author', item.post.authorUserId)
    if (!mine && !sameEngagement(item.post.engagement, latest.post.engagement)) changed.push(item.post.id)
    const post = {
      ...latest.post,
      engagement: mine ? item.post.engagement : latest.post.engagement,
      followedAuthor: followMine ? item.post.followedAuthor : latest.post.followedAuthor,
    }
    const same = sameEngagement(post.engagement, item.post.engagement) && post.followedAuthor === item.post.followedAuthor
      && post.contentPreview === item.post.contentPreview && post.content === item.post.content && post.imageObjectKey === item.post.imageObjectKey
    return same ? item : { ...item, post }
  }
  const shown = new Set()
  const pages = old.pages.map((p, index) => {
    const items = p.items.map(update)
    items.forEach(item => shown.add(item.post.id))
    const last = index === old.pages.length - 1
    const tail = next.pages[Math.min(index, next.pages.length - 1)]
    const unchanged = items.every((item, i) => item === p.items[i])
    if (unchanged && (!last || (p.nextCursor === tail.nextCursor && p.hasMore === tail.hasMore))) return p
    return last ? { ...p, items, nextCursor: tail.nextCursor, hasMore: tail.hasMore } : { ...p, items }
  })
  // New posts: only those the server puts on its first page (newly published or newly followed),
  // newest first, held back so the list under the reader does not move.
  const held = (old.incoming ?? []).filter(item => fresh.has(item.post.id) && !shown.has(item.post.id)).map(item => fresh.get(item.post.id))
  const heldIds = new Set(held.map(item => item.post.id))
  // A post the viewer just deleted may still be in a poll that lags behind: it does not come back.
  const arrivals = next.pages[0].items.filter(item => !shown.has(item.post.id) && !heldIds.has(item.post.id) && !local('deleted', item.post.id))
  const incoming = [...arrivals, ...held]
  const sameIncoming = incoming.length === (old.incoming?.length ?? 0) && incoming.every((item, i) => item.post.id === old.incoming[i].post.id)
  const pagesSame = pages.every((p, i) => p === old.pages[i])
  if (pagesSame && sameIncoming) return { data: old, changed }
  return { data: { ...old, pages, incoming: sameIncoming ? old.incoming : incoming }, changed }
}

// The held posts (or only those in `ids`) go on top of the first page.
export function showIncoming(data, ids = null) {
  const moving = (data?.incoming ?? []).filter(item => !ids || ids.has(item.post.id))
  if (!moving.length) return data
  const [first, ...rest] = data.pages
  const shown = new Set(first.items.map(item => item.post.id))
  return { ...data, incoming: data.incoming.filter(item => !moving.includes(item)), pages: [{ ...first, items: [...moving.filter(item => !shown.has(item.post.id)), ...first.items] }, ...rest] }
}

// Comment pages are offset pages (newest first), so a new comment shifts items across pages:
// every comment appears once, and a comment the viewer just liked keeps its local like state.
export function mergeCommentPoll(old, next, { local = isLocal } = {}) {
  if (!next?.pages) return next
  const before = new Map()
  old?.pages?.forEach(p => p.items.forEach(comment => before.set(comment.id, comment)))
  const seen = new Set()
  const pages = next.pages.map(p => ({
    ...p,
    items: p.items.filter(comment => !seen.has(comment.id) && seen.add(comment.id)).map(comment => {
      const prev = before.get(comment.id)
      if (!prev) return comment
      const merged = local('comment', comment.id) ? { ...comment, liked: prev.liked, likeCount: prev.likeCount } : comment
      return merged.liked === prev.liked && merged.likeCount === prev.likeCount && merged.content === prev.content ? prev : merged
    }),
  }))
  return pages.length === old?.pages?.length && pages
    .every((p, i) => old?.pages?.[i] && p.items.length === old.pages[i].items.length && p.items.every((c, j) => c === old.pages[i].items[j]) && p.total === old.pages[i].total)
    ? old : { ...next, pages }
}
