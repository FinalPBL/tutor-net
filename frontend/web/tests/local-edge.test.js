import { describe, expect, it } from 'vitest'
import { loadUpstreams, resolveRoute } from '../scripts/local-edge.mjs'

const route = (method, path) => resolveRoute(method, path)

describe('local edge routing (deny by default)', () => {
  it.each([
    ['GET', '/api/v1/posts?page=0&size=10'], ['POST', '/api/v1/posts'], ['GET', '/api/v1/posts/p1'], ['PUT', '/api/v1/posts/p1'],
    ['DELETE', '/api/v1/posts/p1'], ['GET', '/api/v1/posts/p1/image-url'], ['GET', '/api/v1/posts/p1/comments'],
    ['POST', '/api/v1/posts/p1/comments'], ['PUT', '/api/v1/posts/p1/like'], ['DELETE', '/api/v1/posts/p1/like'],
    ['PUT', '/api/v1/comments/c1'], ['DELETE', '/api/v1/comments/c1'], ['POST', '/api/v1/images/upload-url'],
    ['PUT', '/api/v1/comments/c1/like'], ['DELETE', '/api/v1/comments/c1/like'],
  ])('%s %s → social', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'social' })
  })

  const U = '3fa85f64-5717-4562-b3fc-2c963f66afa6'
  it.each([
    ['GET', `/api/v1/profiles/${U}/summary`, 'profile'], ['POST', '/api/v1/profiles/directory/lookup', 'profile'],
    ['GET', '/api/v1/feed?itemType=SOCIAL_POST&limit=10', 'feed'],
    ['PUT', `/api/v1/me/following/${U}`, 'graph'], ['DELETE', `/api/v1/me/following/${U}`, 'graph'], ['GET', '/api/v1/me/suggestions', 'graph'],
  ])('PR #93: %s %s → %s', (method, path, service) => {
    expect(route(method, path)).toEqual({ status: 200, service })
  })

  it('PR #93 routes stay narrow', () => {
    expect(route('GET', '/api/v1/profiles/not-a-uuid/summary').status).toBe(404)
    expect(route('PUT', '/api/v1/me/following/not-a-uuid').status).toBe(404)
    expect(route('POST', '/api/v1/feed').status).toBe(405)
    expect(route('GET', '/api/v1/internal/v1/profiles/x/feed-author').status).toBe(404)
  })

  it.each([
    ['GET', '/api/v1/notifications?page=0&size=20'], ['GET', '/api/v1/notifications/unread-count'],
    ['PATCH', '/api/v1/notifications/n1/read'], ['POST', '/api/v1/notifications/read-all'],
  ])('%s %s → notification', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'notification' })
  })

  // Admin routes: exactly the Gateway admin routes (each service authorizes ADMIN again).
  it.each([
    ['GET', '/api/v1/admin/users', 'identity'], ['GET', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'identity'], ['POST', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6/lock', 'identity'],
    ['POST', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6/enable', 'identity'], ['GET', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6/sessions', 'identity'], ['DELETE', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6/sessions/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'identity'],
    ['PUT', '/api/v1/admin/users/3fa85f64-5717-4562-b3fc-2c963f66afa6/roles/TUTOR', 'identity'], ['GET', '/api/v1/admin/roles', 'identity'], ['GET', '/api/v1/admin/permissions', 'identity'],
    ['GET', '/api/v1/admin/roles/TUTOR/permissions', 'identity'], ['DELETE', '/api/v1/admin/roles/TUTOR/permissions/identity.users.read', 'identity'],
    ['GET', '/api/v1/admin/profiles', 'profile'], ['GET', '/api/v1/admin/certificates/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'profile'], ['POST', '/api/v1/admin/tutors/3fa85f64-5717-4562-b3fc-2c963f66afa6/verification', 'profile'],
    ['POST', '/api/v1/admin/certificates/3fa85f64-5717-4562-b3fc-2c963f66afa6/verification', 'profile'],
    ['POST', '/api/v1/subjects', 'skill'], ['PATCH', '/api/v1/subjects/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'skill'], ['PUT', '/api/v1/grades/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'skill'], ['PATCH', '/api/v1/skills/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'skill'],
    ['POST', '/api/v1/skills/relationships', 'skill'], ['GET', '/api/v1/skills/3fa85f64-5717-4562-b3fc-2c963f66afa6/relationships', 'skill'], ['DELETE', '/api/v1/skills/subjects/3fa85f64-5717-4562-b3fc-2c963f66afa6/skills/3fa85f64-5717-4562-b3fc-2c963f66afa6', 'skill'],
    ['GET', '/api/v1/moderation/posts', 'social'], ['GET', '/api/v1/moderation/posts/3fa85f64-5717-4562-b3fc-2c963f66afa6/comments', 'social'], ['POST', '/api/v1/posts/3fa85f64-5717-4562-b3fc-2c963f66afa6/moderation/hide', 'social'], ['POST', '/api/v1/comments/3fa85f64-5717-4562-b3fc-2c963f66afa6/moderation/restore', 'social'],
  ])('%s %s → %s (admin)', (method, path, service) => {
    expect(route(method, path)).toEqual({ status: 200, service })
  })

  it.each([
    ['GET', '/api/v1/admin/users/abc'], ['POST', '/api/v1/admin/tutors/abc/verification'], ['GET', '/api/v1/admin/reviews/3fa85f64-5717-4562-b3fc-2c963f66afa6/visibility'],
    ['GET', '/api/v1/admin/audit'], ['POST', '/api/v1/posts/p1/moderation/hide'],
  ])('%s %s → admin path outside the allowlist is denied (404)', (method, path) => {
    expect(route(method, path).status).toBe(404)
  })

  it.each([
    ['POST', '/api/v1/auth/register'], ['POST', '/api/v1/auth/login'], ['POST', '/api/v1/auth/token/refresh'],
    ['POST', '/api/v1/auth/logout'], ['POST', '/api/v1/auth/verification/request'], ['POST', '/api/v1/auth/verification/confirm'],
    ['GET', '/api/v1/auth/me'], ['GET', '/api/v1/users/me/sessions'],
  ])('%s %s → identity', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'identity' })
  })

  it.each([
    ['GET', '/api/v1/profiles/me'], ['PATCH', '/api/v1/profiles/me'], ['POST', '/api/v1/profiles/me/educations'],
    ['PUT', '/api/v1/profiles/me/avatar'], ['GET', '/api/v1/locations?page=0&size=20'], ['GET', '/api/v1/locations/abc'],
    ['GET', '/api/v1/tutors/abc'], ['GET', '/api/v1/learners/abc'], ['GET', '/api/v1/profiles/abc/avatar'],
  ])('%s %s → profile', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'profile' })
  })

  it.each([
    ['GET', '/api/v1/tutors/abc/capabilities'], ['GET', '/api/v1/tutors/abc/capability'], ['PUT', '/api/v1/tutors/abc/teaching-pairs'], ['PUT', '/api/v1/tutors/abc/skills'], ['GET', '/api/v1/skills'], ['GET', '/api/v1/skills/a540797d-c395-432e-b446-3452aec8ab67'],
  ])('%s %s → skill (tutor capability)', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'skill' })
  })

  it.each([
    ['GET', '/internal/v1/profiles/abc'], ['GET', '/internal/v1/users/abc/access-context'],
    ['GET', '/actuator/health'], ['POST', '/api/v1/client-logs/batch'],
    ['GET', '/api/v1/skills/abc/relationships'],
    ['GET', '/internal/v1/chat-eligibility'], ['GET', '/api/v1/opportunities/abc/offers/xyz'], ['GET', '/api/v1/offers/abc'],
    ['GET', '/.well-known/jwks.json'], ['GET', '/api/v1/auth/unknown'],
  ])('%s %s → denied (404)', (method, path) => {
    expect(route(method, path).status).toBe(404)
  })

  it.each([
    ['GET', '/api/v1/opportunities?page=0&size=20'], ['POST', '/api/v1/opportunities'], ['GET', '/api/v1/opportunities/mine'],
    ['GET', '/api/v1/opportunities/abc'], ['PUT', '/api/v1/opportunities/abc'], ['POST', '/api/v1/opportunities/abc/cancel'],
    ['GET', '/api/v1/opportunities/abc/offers'], ['POST', '/api/v1/opportunities/abc/offers'], ['GET', '/api/v1/offers/mine'],
    ['POST', '/api/v1/offers/abc/accept'], ['POST', '/api/v1/offers/abc/reject'], ['GET', '/api/v1/learning-relationships/mine'],
  ])('%s %s → marketplace', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'marketplace' })
  })

  it.each([['GET', '/api/v1/subjects?activeOnly=true'], ['GET', '/api/v1/subjects/abc'], ['GET', '/api/v1/grades'], ['GET', '/api/v1/grades/abc']])('%s %s → skill', (method, path) => {
    expect(route(method, path)).toEqual({ status: 200, service: 'skill' })
  })

  it('exposes only the methods each Marketplace and Skill route allows', () => {
    expect(route('PUT', '/api/v1/opportunities/mine')).toEqual({ status: 405, allow: ['GET'] })
    expect(route('DELETE', '/api/v1/opportunities/abc')).toEqual({ status: 405, allow: ['GET', 'PUT'] })
    expect(route('GET', '/api/v1/offers/abc/accept')).toEqual({ status: 405, allow: ['POST'] })
    expect(route('DELETE', '/api/v1/subjects')).toEqual({ status: 405, allow: ['GET', 'POST'] })
    expect(route('PUT', '/api/v1/subjects/abc')).toEqual({ status: 405, allow: ['GET'] })
    expect(route('GET', '/api/v1/skills/relationships')).toEqual({ status: 405, allow: ['POST'] })
  })

  it('rejects traversal and wrong methods', () => {
    expect(route('GET', '/api/v1/profiles/me/../../admin/users').status).toBe(400)
    expect(route('GET', '/api/v1//profiles/me').status).toBe(400)
    expect(route('GET', '/api/v1/auth/login')).toEqual({ status: 405, allow: ['POST'] })
    expect(route('DELETE', '/api/v1/locations').status).toBe(405)
  })

  it('accepts only loopback upstreams', () => {
    expect(loadUpstreams({})).toEqual({
      identity: 'http://127.0.0.1:8081', profile: 'http://127.0.0.1:8083',
      marketplace: 'http://127.0.0.1:8084', skill: 'http://127.0.0.1:8085', social: 'http://127.0.0.1:8086', notification: 'http://127.0.0.1:8087',
      feed: 'http://127.0.0.1:8088', graph: 'http://127.0.0.1:8089', messaging: 'http://127.0.0.1:8092',
    })
    expect(() => loadUpstreams({ EDGE_MARKETPLACE_URL: 'http://192.168.1.9:8084' })).toThrow(/loopback/)
    expect(() => loadUpstreams({ EDGE_PROFILE_URL: 'http://10.0.0.5:8083' })).toThrow(/loopback/)
    expect(() => loadUpstreams({ EDGE_IDENTITY_URL: 'https://api.example.com' })).toThrow(/loopback/)
  })
})
