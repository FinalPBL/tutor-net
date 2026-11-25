// Backend Base URL + API path. One setting, VITE_API_URL, names the Backend entry point
// (localhost, public IP or domain, optionally with a path prefix). Every request uses a
// relative API path such as /api/v1/auth/login; nothing else in the source names a host.
//
// - Vite dev server: the browser stays same-origin (/api/...) and vite.config.js proxies
//   /api to VITE_API_URL, so local Backend CORS can stay disabled.
// - Production build (vite build / vite preview): the browser calls VITE_API_URL directly;
//   empty means the API is served from the same origin as the frontend.
//
// Pure module (no import.meta at load time) so vite.config.js can use it in Node.

export function normalizeApiBaseUrl(raw) {
  const value = typeof raw === 'string' ? raw.trim() : ''
  if (!value) return ''
  let url
  try { url = new URL(value) } catch { url = null }
  if (!url || !['http:', 'https:'].includes(url.protocol) || url.username || url.password || url.search || url.hash) {
    throw new Error('Invalid VITE_API_URL: use an absolute http(s) URL without credentials, query or fragment (scheme://host[:port][/prefix]), or leave it empty.')
  }
  return `${url.origin}${url.pathname.replace(/\/+$/, '')}`
}

// Base URL the browser bundle should use for API requests.
export function resolveApiBaseUrl(env = import.meta.env) {
  const base = normalizeApiBaseUrl(env?.VITE_API_URL)
  return env?.DEV ? '' : base
}

// Joins the Base URL and an absolute API path ("/api/...") without duplicate slashes.
export function joinApiUrl(base, path) {
  return `${base || ''}${path}`
}
