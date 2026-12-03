// Static-render helpers for pages that read the Marketplace API through TanStack Query: a signed-in
// session (Identity-shaped token with `sub` and `roles`) and a QueryClient seeded with
// contract-shaped data, so pages render real-data states without network calls.
import { Buffer } from 'node:buffer'
import React from 'react'
import { vi } from 'vitest'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { marketplaceKeys, normalizeOffer, normalizeOpportunity } from '@/entities/opportunity'
import { skillKeys, toCatalogLookup } from '@/entities/skill'
import { GRADES, SUBJECTS } from '@/shared/constants'

export const SESSION_USER = '00000000-0000-4000-8000-0000000000aa'
const uuid = n => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
export const CATALOG = {
  subjects: SUBJECTS.map((subject, index) => ({ id: uuid(100 + index), code: subject.code, name: subject.name, status: 'ACTIVE' })),
  grades: GRADES.map((grade, index) => ({ id: uuid(200 + index), code: grade.code, name: grade.name, status: 'ACTIVE' })),
}
export const subjectId = code => CATALOG.subjects.find(item => item.code === code).id
export const gradeId = code => CATALOG.grades.find(item => item.code === code).id

export function signIn(roles = ['TUTOR'], sub = SESSION_USER) {
  const token = `e30.${Buffer.from(JSON.stringify({ sub, roles })).toString('base64url')}.sig`
  const storage = new Map([['access_token', token]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
}

export function opportunityDto(n, overrides = {}) {
  return {
    id: uuid(n), learnerUserId: uuid(900), subjectId: subjectId('MATH'), gradeId: gradeId('GRADE_10'), title: `Request ${n}`, description: 'Need help',
    teachingMode: 'ONLINE', province: null, district: null, onlinePlatform: 'Meet', sessionsPerWeek: null, tutorRequirements: null,
    feeAmount: null, feeUnit: null, feeNegotiable: false, expectedStartDate: null,
    timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '20:00:00' }], status: 'OPEN',
    createdAt: `2026-11-${String(10 + (n % 18)).padStart(2, '0')}T10:00:00Z`, updatedAt: null, ...overrides,
  }
}

export function seededClient({ open = [], offers = [], sub = SESSION_USER } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: Infinity } } })
  client.setQueryData(marketplaceKeys.open(sub), { pages: [{ items: open.map(normalizeOpportunity), hasNext: false }], pageParams: [0] })
  client.setQueryData(marketplaceKeys.myOffers(sub), offers.map(normalizeOffer))
  client.setQueryData(skillKeys.allSubjects(), toCatalogLookup(CATALOG.subjects))
  client.setQueryData(skillKeys.allGrades(), toCatalogLookup(CATALOG.grades))
  return client
}

export const withClient = (client, element) => React.createElement(QueryClientProvider, { client }, element)
