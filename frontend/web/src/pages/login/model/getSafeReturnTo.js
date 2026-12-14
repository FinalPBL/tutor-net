import { ROUTES } from '@/shared/config'

export function getSafeReturnTo(value) {
  const candidate = value?.startsWith('?') ? new URLSearchParams(value).get('returnTo') : value
  if (!candidate || !candidate.startsWith('/') || candidate.startsWith('//')) return ROUTES.home
  try {
    const base = typeof window !== 'undefined' && window.location?.origin ? window.location.origin : 'http://localhost'
    const target = new URL(candidate, base)
    if (target.origin !== base) return ROUTES.home
    return `${target.pathname}${target.search}${target.hash}`
  } catch {
    return ROUTES.home
  }
}
