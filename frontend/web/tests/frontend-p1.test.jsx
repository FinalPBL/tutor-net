import React from 'react'
import { afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { createMemoryRouter, MemoryRouter } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { loadRemoteNotifications, resetNotifications } from '@/entities/notification'
import { createTutorRequest, INITIAL_REQUEST, updateTutorRequest } from '@/features/create-tutor-request'
import { MessagingPage } from '@/pages/messaging'
import { NotificationsPage } from '@/pages/notifications'
import { api } from '@/shared/api'
import { ROUTES } from '@/shared/config'

const actorId = 'd7cf08cd-ed4d-4df2-a138-9caf96c1d773'
vi.mock('react-router-dom', async importOriginal => ({
  ...await importOriginal(),
  createBrowserRouter: () => null,
}))
vi.mock('@/features/messaging/model/useMessaging', () => ({
  useMessaging: () => ({
    status: 'ready',
    uid: actorId,
    markRead: () => {},
    conversations: [{ id: 'thread', participantId: 'peer', messages: [
      { senderId: actorId, text: 'My sent message', sentAt: '2026-11-06T12:00:00Z' },
    ] }],
  }),
}))

afterEach(() => {
  resetNotifications()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
})

test.each(['SESSION', 'MONTH'])('creates via POST and updates the returned ID via PUT with %s fees', async feeUnit => {
  vi.stubEnv('MODE', 'production')
  const subjectId = '28d3eb76-8593-4e1c-aa36-b48224fc7d01'
  const gradeId = '3858182a-a217-419f-97fa-fff3a9d43fe6'
  const id = '664bca84-90e5-4ee9-b68a-c8ec9dcf330e'
  const catalog = { subjects: [{ id: subjectId, name: 'Math' }], grades: [{ id: gradeId, name: 'Grade 8' }] }
  const values = { ...INITIAL_REQUEST, subjectId, gradeId, description: 'Math tutoring',
    feeAmount: '150000', feeUnit, days: ['MONDAY'], times: ['Evening'] }
  const user = { id: actorId, roles: ['learner'] }
  const created = { id, learnerUserId: actorId, status: 'OPEN' }
  const updated = { ...created, description: 'Updated tutoring request' }
  const post = vi.spyOn(api, 'post').mockResolvedValue({ data: created })
  const put = vi.spyOn(api, 'put').mockResolvedValue({ data: updated })
  await expect(createTutorRequest(user, values, { catalog })).resolves.toEqual(created)
  expect(post).toHaveBeenCalledExactlyOnceWith('/api/v1/opportunities', expect.objectContaining({ subjectId, gradeId, feeUnit }))
  expect(post.mock.calls[0][1]).not.toHaveProperty('id')
  expect(put).not.toHaveBeenCalled()
  await expect(updateTutorRequest(user, created, { ...values, description: updated.description }, { catalog })).resolves.toEqual(updated)
  expect(put).toHaveBeenCalledExactlyOnceWith('/api/v1/opportunities/' + id, expect.objectContaining({ description: updated.description }))
})

test('legacy tutor setup routes to the existing tutor application', async () => {
  const router = createMemoryRouter(routeConfig, { initialEntries: [ROUTES.home] })
  try {
    await router.navigate(ROUTES.tutorProfile)
    expect(router.state.location.pathname).toBe(ROUTES.becomeTutor)
  } finally {
    router.dispose()
  }
})

test('inbox rendering uses the current session subject for recipient filtering and sender attribution', async () => {
  vi.stubGlobal('React', React)
  vi.stubEnv('MODE', 'production')
  const access = 'header.' + btoa(JSON.stringify({ sub: actorId })) + '.signature'
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? access : null })
  vi.spyOn(api, 'get').mockResolvedValue({ data: [
    { id: 'mine', recipientUserId: actorId, title: 'My notification', createdAt: '2026-11-06T12:00:00Z' },
    { id: 'other', recipientUserId: 'someone-else', title: 'Other notification', createdAt: '2026-11-06T12:00:00Z' },
  ] })
  await loadRemoteNotifications({ actorId })
  const render = page => renderToStaticMarkup(<MemoryRouter>{page}</MemoryRouter>)
  const inbox = render(<NotificationsPage />)
  expect(inbox).toContain('My notification')
  expect(inbox).not.toContain('Other notification')
  expect(render(<MessagingPage />)).toMatch(/You: (?:<!-- -->)?My sent message/)
})
