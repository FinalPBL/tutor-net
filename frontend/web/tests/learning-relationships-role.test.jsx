// FIX-13 — My Learning / My Teaching keep only the matches where the signed-in user has that role.
import React from 'react'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

const state = { userId: 'me', relationships: [] }
vi.mock('@/entities/opportunity/model/marketplaceQueries', async () => ({
  ...(await vi.importActual('@/entities/opportunity/model/marketplaceQueries')),
  useMyRelationships: () => ({ data: state.relationships, isPending: false, isError: false, isSuccess: true }),
}))
vi.mock('@/entities/profile', async () => ({
  ...(await vi.importActual('@/entities/profile')),
  useSessionUserId: () => state.userId,
  usePublicPerson: id => ({ name: `Person ${id}`, isPending: false, avatar: { src: null } }),
}))

import { groupRelationshipsByPerson, relationshipsAs } from '@/entities/opportunity'
import { LearningRelationshipsCard } from '@/entities/opportunity/ui/LearningRelationshipsCard'

// "me" holds both roles: learner with tutors T1/T2, tutor for learners L1/L2.
const rel = (id, learnerUserId, tutorUserId, createdAt) => ({ id, learnerUserId, tutorUserId, acceptedOfferId: `o-${id}`, createdAt })
const MIXED = [
  rel('a', 'me', 'T1', '2026-12-01T10:00:00Z'),
  rel('b', 'me', 'T1', '2026-12-01T11:00:00Z'),
  rel('c', 'me', 'T2', '2026-12-02T09:00:00Z'),
  rel('d', 'L1', 'me', '2026-12-02T10:00:00Z'),
  rel('e', 'L2', 'me', '2026-12-02T11:00:00Z'),
  rel('f', 'L1', 'me', '2026-12-02T12:00:00Z'),
]

beforeEach(() => { vi.stubGlobal('React', React); state.userId = 'me'; state.relationships = MIXED })
afterEach(() => vi.unstubAllGlobals())

describe('relationshipsAs', () => {
  test('learner side keeps only matches where the user is the learner', () => {
    expect(relationshipsAs(MIXED, 'learner', 'me').map(item => item.id)).toEqual(['a', 'b', 'c'])
  })
  test('tutor side keeps only matches where the user is the tutor', () => {
    expect(relationshipsAs(MIXED, 'tutor', 'me').map(item => item.id)).toEqual(['d', 'e', 'f'])
  })
  test('the user never appears as their own partner', () => {
    const groups = groupRelationshipsByPerson(relationshipsAs(MIXED, 'learner', 'me'), 'learner')
    expect(groups.map(group => [group.otherId, group.count])).toEqual([['T2', 1], ['T1', 2]])
    expect(groupRelationshipsByPerson(relationshipsAs(MIXED, 'tutor', 'me'), 'tutor').map(group => group.otherId)).not.toContain('me')
    // A (malformed) self-match is dropped on both sides.
    expect(relationshipsAs([rel('x', 'me', 'me')], 'learner', 'me')).toEqual([])
    expect(relationshipsAs([rel('x', 'me', 'me')], 'tutor', 'me')).toEqual([])
  })
  test('a TUTOR-only account (the screenshot case) has nothing on the learner side', () => {
    const tutorOnly = Array.from({ length: 17 }, (_, i) => rel(`r${i}`, i % 2 ? 'L1' : 'L2', 'me'))
    expect(relationshipsAs(tutorOnly, 'learner', 'me')).toEqual([])
    expect(relationshipsAs(tutorOnly, 'tutor', 'me')).toHaveLength(17)
  })
  test('without a signed-in user nothing is shown', () => {
    expect(relationshipsAs(MIXED, 'learner', null)).toEqual([])
    expect(relationshipsAs(undefined, 'tutor', 'me')).toEqual([])
  })
})

describe('Learning relationships sidebar card counts its own side only', () => {
  const render = role => renderToStaticMarkup(<MemoryRouter><LearningRelationshipsCard role={role} /></MemoryRouter>)
  test('learner: 2 tutors · 3 matched requests, never the user', () => {
    const markup = render('learner')
    expect(markup).toContain('2 tutors · 3 matched requests')
    expect(markup).toContain('Person T2')
    expect(markup).not.toContain('Person me')
  })
  test('tutor: 2 learners · 3 matched requests, never the user', () => {
    const markup = render('tutor')
    expect(markup).toContain('2 learners · 3 matched requests')
    expect(markup).not.toContain('Person me')
  })
  test('no matches on that side shows the empty text', () => {
    state.relationships = MIXED.filter(item => item.tutorUserId === 'me')
    expect(render('learner')).toContain('When you accept a tutor’s offer, the match appears here.')
  })
})
