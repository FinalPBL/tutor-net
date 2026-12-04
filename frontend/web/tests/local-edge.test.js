import { describe, expect, it } from 'vitest'
import { loadUpstreams, resolveRoute } from '../scripts/local-edge-router.js'

const route = (method, path) => resolveRoute(method, path)

describe('local edge routing (deny by default)', () => {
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
    ['GET', '/internal/v1/profiles/abc'], ['GET', '/internal/v1/users/abc/access-context'],
    ['GET', '/api/v1/admin/users'], ['GET', '/api/v1/admin/profiles'], ['POST', '/api/v1/admin/tutors/abc/verification'],
    ['GET', '/actuator/health'], ['POST', '/api/v1/client-logs/batch'],
    ['GET', '/api/v1/tutors/abc/capabilities'], ['PUT', '/api/v1/tutors/abc/skills'], ['GET', '/api/v1/subjects'],
    ['GET', '/api/v1/opportunities'], ['GET', '/.well-known/jwks.json'], ['GET', '/api/v1/auth/unknown'],
  ])('%s %s → denied (404)', (method, path) => {
    expect(route(method, path).status).toBe(404)
  })

  it('rejects traversal and wrong methods', () => {
    expect(route('GET', '/api/v1/profiles/me/../../admin/users').status).toBe(400)
    expect(route('GET', '/api/v1//profiles/me').status).toBe(400)
    expect(route('GET', '/api/v1/auth/login')).toEqual({ status: 405, allow: ['POST'] })
    expect(route('DELETE', '/api/v1/locations').status).toBe(405)
  })

  it('accepts only loopback upstreams', () => {
    expect(loadUpstreams({})).toEqual({ identity: 'http://127.0.0.1:8081', profile: 'http://127.0.0.1:8083' })
    expect(() => loadUpstreams({ EDGE_PROFILE_URL: 'http://10.0.0.5:8083' })).toThrow(/loopback/)
    expect(() => loadUpstreams({ EDGE_IDENTITY_URL: 'https://api.example.com' })).toThrow(/loopback/)
  })
})
