/* global process */

const LOOPBACK_HOSTS = new Set(['127.0.0.1', 'localhost', '::1', '[::1]'])

// Upstreams default to the official local runbooks (Identity :8081, Profile :8083) and
// can be overridden, but only with loopback HTTP(S) URLs.
export function loadUpstreams(env = process.env) {
  const upstreams = {
    identity: env.EDGE_IDENTITY_URL || 'http://127.0.0.1:8081',
    profile: env.EDGE_PROFILE_URL || 'http://127.0.0.1:8083',
  }
  for (const [name, value] of Object.entries(upstreams)) {
    const url = new URL(value)
    if (!['http:', 'https:'].includes(url.protocol) || !LOOPBACK_HOSTS.has(url.hostname) || url.pathname !== '/' || url.search || url.username) {
      throw new Error(`EDGE_${name.toUpperCase()}_URL must be a loopback origin, got ${value}`)
    }
    upstreams[name] = url.origin
  }
  return upstreams
}

const ID = '[^/]+'
// [service, methods, path pattern]. Source: services/identity-service/docs/identity/openapi.yaml
// (public auth + own account) and services/profile-service/docs/openapi.json (non-admin,
// non-internal). Order matters only for readability: patterns do not overlap.
export const ROUTES = [
  ['identity', ['POST'], /^\/api\/v1\/auth\/(register|login|refresh|token\/refresh|logout|verification\/request|verification\/confirm|password\/reset\/request|password\/reset\/confirm|password-reset-requests|password-resets\/confirm|email-verifications\/confirm|email-verifications\/resend|google)$/],
  ['identity', ['GET'], /^\/api\/v1\/auth\/me$/],
  ['identity', ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'], /^\/api\/v1\/users\/me(\/.*)?$/],
  ['identity', ['GET'], new RegExp(`^/api/v1/usernames/${ID}/availability$`)],

  ['profile', ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'], /^\/api\/v1\/profiles\/me(\/.*)?$/],
  ['profile', ['GET'], new RegExp(`^/api/v1/profiles/${ID}/avatar$`)],
  ['profile', ['GET'], new RegExp(`^/api/v1/tutors/${ID}$`)],
  ['profile', ['GET'], new RegExp(`^/api/v1/tutors/${ID}/certificates/${ID}/file$`)],
  ['profile', ['GET'], new RegExp(`^/api/v1/learners/${ID}$`)],
  ['profile', ['GET'], new RegExp(`^/api/v1/locations(/${ID})?$`)],
]

// Never routed, even if a future pattern would match (BE-011: admin paths overlap).
const DENIED = [/^\/internal(\/|$)/, /^\/api\/v1\/admin(\/|$)/, /^\/actuator(\/|$)/, /^\/api\/v1\/client-logs(\/|$)/]

export function resolveRoute(method, rawPath) {
  let path
  try { path = decodeURI(rawPath.split('?')[0]) } catch { return { status: 400 } }
  if (path.includes('..') || path.includes('//')) return { status: 400 }
  if (DENIED.some(pattern => pattern.test(path))) return { status: 404 }
  const matches = ROUTES.filter(([, , pattern]) => pattern.test(path))
  if (matches.length === 0) return { status: 404 }
  const route = matches.find(([, methods]) => methods.includes(method))
  if (!route) return { status: 405, allow: [...new Set(matches.flatMap(([, methods]) => methods))] }
  return { status: 200, service: route[0] }
}
