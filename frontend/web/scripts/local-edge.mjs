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
import { loadUpstreams, resolveRoute, ROUTES } from './local-edge-router.js'
export { loadUpstreams, resolveRoute, ROUTES }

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
