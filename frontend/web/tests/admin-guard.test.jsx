import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { Buffer } from 'node:buffer'
import { tokenStore } from '@/shared/api'
import { isAdminToken, rolesFromToken } from '@/entities/session'
import { AdminGuard } from '@/pages/admin'

const token = roles => `h.${Buffer.from(JSON.stringify({ sub: '3fa85f64-5717-4562-b3fc-2c963f66afa6', roles })).toString('base64url')}.s`
beforeEach(() => {
  vi.stubGlobal('React', React)
  const values = new Map()
  vi.stubGlobal('localStorage', { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, String(value)), removeItem: key => values.delete(key) })
})
afterEach(() => { tokenStore.clear(); vi.unstubAllGlobals() })
const render = () => renderToStaticMarkup(<MemoryRouter initialEntries={['/admin']}><AdminGuard><p>ADMIN CONTENT</p></AdminGuard></MemoryRouter>)

test('ADMIN is read from the token roles claim only, and never becomes an account mode', () => {
  expect(isAdminToken(token(['ADMIN', 'LEARNER']))).toBe(true)
  expect(isAdminToken(token(['TUTOR', 'LEARNER']))).toBe(false)
  expect(isAdminToken('not-a-token')).toBe(false)
  expect(isAdminToken(null)).toBe(false)
  expect(rolesFromToken(token(['ADMIN']))).toEqual([])
})

test('learners and tutors are refused; admins see the dashboard', () => {
  tokenStore.set(token(['LEARNER']), 'r')
  expect(render()).toContain('Admin access required')
  tokenStore.set(token(['TUTOR']), 'r')
  expect(render()).toContain('Admin access required')
  tokenStore.set(token(['ADMIN']), 'r')
  const markup = render()
  expect(markup).toContain('ADMIN CONTENT')
  expect(markup).not.toContain('Admin access required')
})

test('a guest never sees admin content', () => {
  tokenStore.clear()
  expect(render()).not.toContain('ADMIN CONTENT')
})
