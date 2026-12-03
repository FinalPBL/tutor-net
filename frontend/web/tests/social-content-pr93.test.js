// SOCIAL-01..03 (PR #93): one Social Content data layer, batched author lookup, comment likes.
import { describe, expect, test, vi } from 'vitest'
import { QueryClient } from '@tanstack/react-query'
import { createDirectoryLoader } from '@/entities/profile/model/profileDirectory'
import { normalizeComment, socialAuthor } from '@/entities/post/model/socialContract'
import { patchSocialPost, removeSocialPost, socialKeys } from '@/entities/post/model/socialQueries'

const id = n => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const tick = () => new Promise(resolve => setTimeout(resolve, 5))

describe('Profile directory loader', () => {
  test('ids asked for in the same tick go out in one lookup; hidden ids resolve to null', async () => {
    const lookup = vi.fn(async ids => ids.filter(x => x !== id(2)).map(userId => ({ userId, fullName: `User ${userId.slice(-1)}`, avatarUrl: null, role: 'TUTOR' })))
    const load = createDirectoryLoader(lookup)
    const cards = await Promise.all([load(id(1)), load(id(2)), load(id(3)), load(id(1))])
    expect(lookup).toHaveBeenCalledTimes(1)
    expect(lookup.mock.calls[0][0]).toEqual([id(1), id(2), id(3)])
    expect(cards.map(card => card?.fullName ?? null)).toEqual(['User 1', null, 'User 3', 'User 1'])
  })
  test('more than 30 ids are split into lookups of at most 30', async () => {
    const lookup = vi.fn(async ids => ids.map(userId => ({ userId, fullName: 'x', role: 'LEARNER' })))
    const load = createDirectoryLoader(lookup)
    await Promise.all(Array.from({ length: 65 }, (_, n) => load(id(n))))
    expect(lookup.mock.calls.map(call => call[0].length)).toEqual([30, 30, 5])
  })
  test('a failed lookup rejects only the ids of that request', async () => {
    const lookup = vi.fn(async () => { throw Object.assign(new Error('down'), { response: { status: 503 } }) })
    const load = createDirectoryLoader(lookup)
    await expect(load(id(1))).rejects.toThrow('down')
    await tick()
  })
})

describe('author header', () => {
  const now = Date.parse('2026-12-03T12:00:00Z')
  test('the viewer sees their own Profile name', () => {
    expect(socialAuthor(id(1), { sessionUserId: id(1), ownName: 'Trịnh Gia Hân', createdAt: now - 120_000, now })).toMatchObject({ name: 'Trịnh Gia Hân', mine: true, kind: null, subtitle: '2m', initials: 'TG' })
  })
  test('a published author: name, role and a profile kind for the link', () => {
    const card = { userId: id(2), fullName: 'Smoke Tutor', role: 'TUTOR' }
    expect(socialAuthor(id(2), { sessionUserId: id(1), card, createdAt: now - 3 * 3_600_000, now })).toMatchObject({ name: 'Smoke Tutor', kind: 'tutor', subtitle: 'Tutor · 3h' })
  })
  test('an author the directory does not return: neutral label, no link, nothing guessed', () => {
    expect(socialAuthor(id(3), { sessionUserId: id(1), card: null, createdAt: now, now })).toMatchObject({ name: 'TutorNET member', kind: null, subtitle: 'Just now' })
  })
})

test('comments carry the PR #93 like fields', () => {
  expect(normalizeComment({ id: 'c1', postId: 'p1', authorUserId: id(1), content: 'Hi', createdAt: '2026-12-03T10:00:00Z', likeCount: 2, likedByActor: true }))
    .toMatchObject({ id: 'c1', likeCount: 2, liked: true })
  expect(normalizeComment({ id: 'c2', content: 'x' })).toMatchObject({ likeCount: 0, liked: false })
})

describe('post cache updates in place (nothing moves)', () => {
  const post = (n, likes = 0) => ({ id: `p${n}`, authorUserId: id(n), engagement: { likes, comments: 0 }, liked: false })
  function client() {
    const qc = new QueryClient()
    qc.setQueryData(socialKeys.posts('me'), { pages: [{ items: [post(1), post(2), post(3)] }], pageParams: [0] })
    qc.setQueryData(['social', 'me', 'feed'], { pages: [{ items: [{ id: 'f1', post: post(2) }, { id: 'f2', post: post(3) }] }], pageParams: [null] })
    qc.setQueryData(socialKeys.post('me', 'p2'), post(2))
    return qc
  }
  test('a like changes every copy of the post and keeps the order', () => {
    const qc = client()
    patchSocialPost(qc, 'me', 'p2', current => ({ liked: true, engagement: { ...current.engagement, likes: 1 } }))
    expect(qc.getQueryData(socialKeys.posts('me')).pages[0].items.map(p => [p.id, p.liked])).toEqual([['p1', false], ['p2', true], ['p3', false]])
    expect(qc.getQueryData(['social', 'me', 'feed']).pages[0].items.map(i => [i.post.id, i.post.engagement.likes])).toEqual([['p2', 1], ['p3', 0]])
    expect(qc.getQueryData(socialKeys.post('me', 'p2')).liked).toBe(true)
  })
  test('a deleted post leaves every list', () => {
    const qc = client()
    removeSocialPost(qc, 'me', 'p2')
    expect(qc.getQueryData(socialKeys.posts('me')).pages[0].items.map(p => p.id)).toEqual(['p1', 'p3'])
    expect(qc.getQueryData(['social', 'me', 'feed']).pages[0].items.map(i => i.post.id)).toEqual(['p3'])
    expect(qc.getQueryData(socialKeys.post('me', 'p2'))).toBeUndefined()
  })
})

// ---- SOCIAL-04 / SOCIAL-06
import { normalizeFeedPost } from '@/entities/post/model/socialContract'
import { addPendingPost, dropPendingPosts, setAuthorFollowed } from '@/entities/post/model/socialQueries'
import { mergeRanked } from '@/pages/home/model/mergeRanked'

describe('Feed (SOCIAL-06)', () => {
  test('a Feed item becomes a preview post without a like state', () => {
    const post = normalizeFeedPost({ itemId: 'i1', itemType: 'SOCIAL_POST', sourceId: 'p1', authorUserId: id(1), followedAuthor: true, publishedAt: '2026-12-03T10:00:00Z',
      payload: { contentPreview: 'Hello', imageObjectKey: 'k', likeCount: 3, commentCount: 1, authorName: null } })
    expect(post).toMatchObject({ id: 'p1', source: 'feed', preview: true, liked: null, followedAuthor: true, imageObjectKey: 'k', engagement: { likes: 3, comments: 1 } })
    expect(normalizeFeedPost({ itemType: 'TUTORING_OPPORTUNITY', sourceId: 'o1' })).toBeNull()
  })
  test('tutoring requests are slotted in by time without re-ordering the ranked posts', () => {
    const posts = [{ id: 'a', createdAt: 10 }, { id: 'b', createdAt: 50 }, { id: 'c', createdAt: 20 }]
    const requests = [{ id: 'r1', createdAt: 60 }, { id: 'r2', createdAt: 15 }]
    const merged = mergeRanked(posts, requests).map(item => item.id)
    expect(merged.filter(x => !x.startsWith('r'))).toEqual(['a', 'b', 'c'])
    expect(merged).toEqual(['r1', 'r2', 'a', 'b', 'c']) // both requests are newer than 'a'
  })
  test('a new post stays pending until the Feed returns it, and a delete removes it there too', () => {
    const qc = new QueryClient()
    addPendingPost(qc, 'me', { id: 'p9', authorUserId: id(1), engagement: { likes: 0, comments: 0 } })
    expect(qc.getQueryData(socialKeys.pending('me')).map(p => p.id)).toEqual(['p9'])
    dropPendingPosts(qc, 'me', new Set(['p9']))
    expect(qc.getQueryData(socialKeys.pending('me'))).toEqual([])
    addPendingPost(qc, 'me', { id: 'p8', authorUserId: id(1), engagement: { likes: 0, comments: 0 } })
    removeSocialPost(qc, 'me', 'p8')
    expect(qc.getQueryData(socialKeys.pending('me'))).toEqual([])
  })
})

test('follow state changes on every loaded post of the author, in place (SOCIAL-04)', () => {
  const qc = new QueryClient()
  const item = (n, author) => ({ id: `post-p${n}`, post: { id: `p${n}`, authorUserId: author, followedAuthor: false, engagement: { likes: 0, comments: 0 } } })
  qc.setQueryData(socialKeys.feed('me'), { pages: [{ items: [item(1, id(7)), item(2, id(8)), item(3, id(7))] }], pageParams: [null] })
  setAuthorFollowed(qc, 'me', id(7), true)
  expect(qc.getQueryData(socialKeys.feed('me')).pages[0].items.map(i => [i.post.id, i.post.followedAuthor])).toEqual([['p1', true], ['p2', false], ['p3', true]])
})

// ---- Feed auto-refresh (polling merge)
import { asLocalWrite, markLocal, mergeCommentPoll, mergeFeedPoll, pollMerge, resetLocalMarks, showIncoming } from '@/entities/post/model/feedSync'

describe('Feed poll merge', () => {
  const entry = (n, likes = 0, extra = {}) => ({ id: `post-p${n}`, post: { id: `p${n}`, authorUserId: id(n), followedAuthor: false, engagement: { likes, comments: 0 }, ...extra } })
  const data = (...items) => ({ pages: [{ items, nextCursor: null, hasMore: false }], pageParams: [null] })
  test('posts on screen keep their order and take the new counts; new posts are held back', () => {
    resetLocalMarks()
    const old = data(entry(1), entry(2), entry(3))
    const { data: merged, changed } = mergeFeedPoll(old, data(entry(4), entry(3), entry(1, 2), entry(2)))
    expect(merged.pages[0].items.map(i => [i.post.id, i.post.engagement.likes])).toEqual([['p1', 2], ['p2', 0], ['p3', 0]])
    expect(merged.pages[0].items[1]).toBe(old.pages[0].items[1])
    expect(merged.incoming.map(i => i.post.id)).toEqual(['p4'])
    expect(changed).toEqual(['p1'])
    expect(showIncoming(merged).pages[0].items.map(i => i.post.id)).toEqual(['p4', 'p1', 'p2', 'p3'])
  })
  test('an identical answer keeps the same object (no re-render)', () => {
    resetLocalMarks()
    const old = data(entry(1), entry(2))
    expect(mergeFeedPoll(old, data(entry(1), entry(2))).data).toBe(old)
  })
  test('a like or follow made a moment ago is not undone by a poll that lags behind', () => {
    resetLocalMarks()
    markLocal('post', 'p1')
    markLocal('author', id(2))
    const old = data(entry(1, 1), entry(2, 0, { followedAuthor: true }))
    const { data: merged, changed } = mergeFeedPoll(old, data(entry(1, 0), entry(2, 0, { followedAuthor: false })))
    expect(merged).toBe(old)
    expect(changed).toEqual([])
  })
  test('a post missing from the poll stays in place and is checked once', () => {
    resetLocalMarks()
    const old = data(entry(1), entry(2))
    const first = mergeFeedPoll(old, data(entry(1)))
    expect(first.data.pages[0].items.map(i => i.post.id)).toEqual(['p1', 'p2'])
    expect(first.changed).toEqual(['p2'])
    expect(mergeFeedPoll(first.data, data(entry(1))).changed).toEqual([])
  })
  test('local writes (optimistic change, show new posts) are stored as is, not merged', () => {
    const merge = pollMerge(() => 'merged')
    expect(merge({}, 'next')).toBe('merged')
    expect(asLocalWrite(() => merge({}, 'next'))).toBe('next')
  })
  test('a post the viewer just deleted is not offered again by a lagging poll', () => {
    resetLocalMarks()
    markLocal('deleted', 'p9')
    expect(mergeFeedPoll(data(entry(1)), data(entry(9), entry(1))).data.incoming ?? []).toEqual([])
  })
  test('comments: one entry per comment and a local like is kept', () => {
    resetLocalMarks()
    const c = (n, likeCount = 0, liked = false) => ({ id: `c${n}`, content: 'x', likeCount, liked })
    const old = { pages: [{ items: [c(2, 1, true), c(1)], total: 2 }], pageParams: [0] }
    markLocal('comment', 'c2')
    const merged = mergeCommentPoll(old, { pages: [{ items: [c(3), c(2, 0, false)], total: 3 }, { items: [c(1), c(1)], total: 3 }], pageParams: [0, 1] })
    expect(merged.pages.flatMap(p => p.items).map(x => [x.id, x.likeCount, x.liked])).toEqual([['c3', 0, false], ['c2', 1, true], ['c1', 0, false]])
  })
})
