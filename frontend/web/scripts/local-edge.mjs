#!/usr/bin/env node
// Local development edge: one Backend Base URL (VITE_API_URL) in front of several real
// services, routed by exact contract paths. Development only, loopback only.
//
//   npm run edge:local            → http://127.0.0.1:8090
//   VITE_API_URL=http://localhost:8090 npm run dev
//
// Mirrors the API Gateway posture: deny by default, internal/admin never exposed,
// inbound Forwarded/X-Forwarded-* removed, no retries, no body logging.
// Production uses the API Gateway, not this script.
import http from 'node:http'
import { pathToFileURL } from 'node:url'

const LOOPBACK_HOSTS = new Set(['127.0.0.1', 'localhost', '::1', '[::1]'])

// Upstreams default to the official local runbooks (Identity :8081, Profile :8083) and the
// Phase 2A/2B local runs (Marketplace :8084, Skill :8085). Overrides must be loopback HTTP(S) URLs.
export function loadUpstreams(env = process.env) {
  const upstreams = {
    identity: env.EDGE_IDENTITY_URL || 'http://127.0.0.1:8081',
    profile: env.EDGE_PROFILE_URL || 'http://127.0.0.1:8083',
    marketplace: env.EDGE_MARKETPLACE_URL || 'http://127.0.0.1:8084',
    skill: env.EDGE_SKILL_URL || 'http://127.0.0.1:8085',
    social: env.EDGE_SOCIAL_URL || 'http://127.0.0.1:8086',
    notification: env.EDGE_NOTIFICATION_URL || 'http://127.0.0.1:8087',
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
// (public auth + own account), services/profile-service/docs/openapi.json (non-admin,
// non-internal), the Marketplace public routes of the API Gateway
// (infrastructure/kubernetes/ops2/gateway/workload.yaml lines 109-119) and Skill catalog reads
// (SubjectController, GradeController GET only; admin writes are not exposed).
// Order matters only for readability: patterns do not overlap.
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

  ['marketplace', ['GET', 'POST'], /^\/api\/v1\/opportunities$/],
  ['marketplace', ['GET'], /^\/api\/v1\/opportunities\/mine$/],
  ['marketplace', ['GET', 'PUT'], new RegExp(`^/api/v1/opportunities/(?!mine$)${ID}$`)],
  ['marketplace', ['POST'], new RegExp(`^/api/v1/opportunities/${ID}/cancel$`)],
  ['marketplace', ['GET', 'POST'], new RegExp(`^/api/v1/opportunities/${ID}/offers$`)],
  ['marketplace', ['GET'], /^\/api\/v1\/offers\/mine$/],
  ['marketplace', ['POST'], new RegExp(`^/api/v1/offers/(?!mine$)${ID}/(accept|reject)$`)],
  ['marketplace', ['GET'], /^\/api\/v1\/learning-relationships\/mine$/],

  ['skill', ['GET'], new RegExp(`^/api/v1/(subjects|grades)(/${ID})?$`)],
  // Tutor capability (Skill TutorCapabilityController); /api/v1/tutors/{id} itself is Profile.
  ['skill', ['GET'], new RegExp(`^/api/v1/tutors/${ID}/(capability|capabilities)$`)],
  ['skill', ['PUT'], new RegExp(`^/api/v1/tutors/${ID}/(teaching-pairs|skills)$`)],
  ['skill', ['GET'], /^\/api\/v1\/skills(\/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})?$/],

  // Social Content (SocialContentController): posts, comments, likes, image upload URLs.
  // Moderation (ADMIN) and client logs are not exposed.
  ['social', ['GET', 'POST'], /^\/api\/v1\/posts$/],
  ['social', ['GET', 'PUT', 'DELETE'], new RegExp(`^/api/v1/posts/${ID}$`)],
  ['social', ['GET'], new RegExp(`^/api/v1/posts/${ID}/image-url$`)],
  ['social', ['GET', 'POST'], new RegExp(`^/api/v1/posts/${ID}/comments$`)],
  ['social', ['POST', 'PUT', 'DELETE'], new RegExp(`^/api/v1/posts/${ID}/like$`)],
  ['social', ['PUT', 'DELETE'], new RegExp(`^/api/v1/comments/${ID}$`)],
  ['social', ['POST'], /^\/api\/v1\/images\/upload-url$/],

  // Notification (NotificationController): own inbox only.
  ['notification', ['GET'], /^\/api\/v1\/notifications(\/unread-count)?$/],
  ['notification', ['PATCH'], new RegExp(`^/api/v1/notifications/(?!unread-count$)${ID}/read$`)],
  ['notification', ['POST'], /^\/api\/v1\/notifications\/read-all$/],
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

const HOP_BY_HOP = ['connection', 'keep-alive', 'proxy-connection', 'transfer-encoding', 'upgrade', 'te', 'trailer', 'proxy-authorization', 'proxy-authenticate']

function forwardHeaders(headers, target) {
  const out = { ...headers }
  for (const name of [...HOP_BY_HOP, 'forwarded', 'x-real-ip']) delete out[name]
  for (const name of Object.keys(out)) if (name.startsWith('x-forwarded-')) delete out[name]
  out.host = new URL(target).host
  return out
}

function problem(res, status, code, title, extra = {}) {
  res.writeHead(status, { 'Content-Type': 'application/problem+json', 'Cache-Control': 'no-store', ...extra })
  res.end(JSON.stringify({ type: 'about:blank', title, status, code, detail: title }))
}

export function createEdge(upstreams = loadUpstreams(), log = console.log) {
  return http.createServer((req, res) => {
    const started = Date.now()
    const path = (req.url || '/').split('?')[0]
    const route = resolveRoute(req.method, req.url || '/')
    const done = (status, service = '-') => log(`${req.method} ${path} → ${service} ${status} ${Date.now() - started}ms`)
    if (route.status === 400) { problem(res, 400, 'EDGE_BAD_PATH', 'Bad request path'); return done(400) }
    if (route.status === 404) { problem(res, 404, 'EDGE_ROUTE_NOT_ALLOWED', 'Route is not exposed by the local edge'); return done(404) }
    if (route.status === 405) { problem(res, 405, 'METHOD_NOT_ALLOWED', 'Method not allowed', { Allow: route.allow.join(', ') }); return done(405) }

    const target = upstreams[route.service]
    const upstream = http.request(new URL(req.url, target), {
      method: req.method,
      headers: forwardHeaders(req.headers, target),
      timeout: 30_000,
    }, (upstreamRes) => {
      const headers = { ...upstreamRes.headers }
      for (const name of HOP_BY_HOP) delete headers[name]
      res.writeHead(upstreamRes.statusCode, headers)
      upstreamRes.pipe(res)
      upstreamRes.on('end', () => done(upstreamRes.statusCode, route.service))
    })
    upstream.on('timeout', () => upstream.destroy(new Error('timeout')))
    upstream.on('error', () => {
      if (!res.headersSent) problem(res, 502, 'EDGE_UPSTREAM_UNAVAILABLE', `${route.service} is not reachable`)
      else res.destroy()
      done(502, route.service)
    })
    req.pipe(upstream)
  })
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  const port = Number(process.env.LOCAL_EDGE_PORT || 8090)
  const upstreams = loadUpstreams()
  createEdge(upstreams).listen(port, '127.0.0.1', () => {
    console.log(`[local-edge] http://127.0.0.1:${port} → ${JSON.stringify(upstreams)} (deny by default)`)
  })
}
