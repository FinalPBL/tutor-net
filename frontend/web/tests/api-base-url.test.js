import { describe, expect, it } from 'vitest'
import { joinApiUrl, normalizeApiBaseUrl, resolveApiBaseUrl } from '@/shared/config/apiConfig'
import { createDevProxy } from '../vite.config.js'

describe('Backend Base URL (VITE_API_URL)', () => {
  it.each([
    ['http://localhost:8081', 'http://localhost:8081'],
    ['http://localhost:8081/', 'http://localhost:8081'],
    ['  http://203.0.113.10:8080  ', 'http://203.0.113.10:8080'],
    ['https://api.example.com', 'https://api.example.com'],
    ['https://example.com/backend//', 'https://example.com/backend'],
    ['HTTPS://API.Example.COM', 'https://api.example.com'],
  ])('normalizes %s', (raw, expected) => {
    expect(normalizeApiBaseUrl(raw)).toBe(expected)
  })

  it.each([undefined, null, '', '   '])('treats %s as same-origin', (raw) => {
    expect(normalizeApiBaseUrl(raw)).toBe('')
  })

  it.each(['localhost:8081', '/api', 'ftp://example.com', 'https://user:pass@example.com', 'https://example.com?x=1', 'https://example.com#a', 'not a url'])(
    'rejects %s', (raw) => {
      expect(() => normalizeApiBaseUrl(raw)).toThrow(/Invalid VITE_API_URL/)
    },
  )

  it('production bundle calls the Base URL directly; dev server stays same-origin', () => {
    expect(resolveApiBaseUrl({ DEV: false, VITE_API_URL: 'https://api.example.com/' })).toBe('https://api.example.com')
    expect(resolveApiBaseUrl({ DEV: false, VITE_API_URL: '' })).toBe('')
    expect(resolveApiBaseUrl({ DEV: true, VITE_API_URL: 'http://localhost:8081' })).toBe('')
  })

  it('joins Base URL and API path without duplicate slashes', () => {
    const base = normalizeApiBaseUrl('https://api.example.com/')
    expect(joinApiUrl(base, '/api/v1/auth/token/refresh')).toBe('https://api.example.com/api/v1/auth/token/refresh')
    expect(joinApiUrl('', '/api/v1/auth/token/refresh')).toBe('/api/v1/auth/token/refresh')
  })

  it('dev proxy forwards /api to the same VITE_API_URL', () => {
    expect(createDevProxy({ VITE_API_URL: 'http://localhost:8081/' })).toEqual({
      '/api': { target: 'http://localhost:8081', changeOrigin: true, secure: true },
    })
    expect(createDevProxy({ VITE_API_URL: '' })).toBeUndefined()
    expect(createDevProxy({ TUTORNET_API_PROXY_TARGET: 'http://localhost:8081' })).toBeUndefined()
  })
})
