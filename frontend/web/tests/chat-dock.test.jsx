// FIX-30 Floating Chat Window: per-account windows kept across pages, at most 2 open when wide
// enough, minimized ones as avatars with the unread count, drafts kept, mobile keeps the page.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'

vi.mock('@/shared/config', async original => ({ ...(await original()), isChatConfigured: () => true }))
const dock = await import('@/features/chat-dock')
const { closeChatWindow, layoutDock, maxOpenWindows, minimizeChatWindow, openChatWindow, resetChatDock, getChatDock, chatDockAllowed, ChatDock } = dock
const { getChatDraft, setChatDraft } = await import('@/features/chat-thread')
const { chatKeys } = await import('@/entities/chat')
const { queryClient: appQueryClient } = await import('@/shared/api/queryClient')

const jwt = sub => `e30.${btoa(JSON.stringify({ sub, roles: ['LEARNER'] })).replace(/=+$/, '')}.sig`
const storage = new Map()
beforeEach(() => {
  vi.stubGlobal('React', React)
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, String(value)), removeItem: key => storage.delete(key) })
  storage.clear(); resetChatDock()
})
afterEach(() => vi.unstubAllGlobals())

test('windows: most recent first, reopen brings one back, minimize and close; another account starts empty', () => {
  openChatWindow('me', 'c1'); openChatWindow('me', 'c2'); openChatWindow('me', 'c1')
  expect(getChatDock().windows.map(item => item.id)).toEqual(['c1', 'c2'])
  minimizeChatWindow('me', 'c2')
  expect(getChatDock().windows).toEqual([{ id: 'c1', minimized: false }, { id: 'c2', minimized: true }])
  openChatWindow('me', 'c2')
  expect(getChatDock().windows[0]).toEqual({ id: 'c2', minimized: false })
  closeChatWindow('me', 'c1')
  expect(getChatDock().windows.map(item => item.id)).toEqual(['c2'])
  setChatDraft('me', 'c2', 'half a sentence')
  openChatWindow('other', 'c9')
  expect(getChatDock()).toEqual({ userId: 'other', windows: [{ id: 'c9', minimized: false }] })
  expect(getChatDraft('me', 'c2')).toBe('') // drafts of the previous account are dropped
})

test('two windows only when they fit beside the avatar column; none on mobile (full-page Messaging)', () => {
  expect(maxOpenWindows(390)).toBe(0)
  expect(maxOpenWindows(767)).toBe(0)
  expect(maxOpenWindows(800)).toBe(1)
  expect(maxOpenWindows(1280)).toBe(2)
  const windows = [{ id: 'a', minimized: false }, { id: 'b', minimized: false }, { id: 'c', minimized: false }, { id: 'd', minimized: true }]
  expect(layoutDock(windows, 2)).toEqual({ open: windows.slice(0, 2), bubbles: windows.slice(2) })
  expect(layoutDock(windows, 1).bubbles.map(item => item.id)).toEqual(['b', 'c', 'd'])
})

test('drafts are per account and conversation; empty text removes the draft', () => {
  setChatDraft('me', 'c1', 'hello')
  expect(getChatDraft('me', 'c1')).toBe('hello')
  expect(getChatDraft('peer', 'c1')).toBe('')
  setChatDraft('me', 'c1', '')
  expect(getChatDraft('me', 'c1')).toBe('')
})

test('no dock on the Messaging page or in the admin console', () => {
  expect(chatDockAllowed('/')).toBe(true)
  expect(chatDockAllowed('/my-learning')).toBe(true)
  expect(chatDockAllowed('/messaging')).toBe(false)
  expect(chatDockAllowed('/admin/users')).toBe(false)
})

const renderDock = (route = '/') => renderToStaticMarkup(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { enabled: false } } })}><MemoryRouter initialEntries={[route]}><ChatDock /></MemoryRouter></QueryClientProvider>)
test('renders an open window (header actions, thread, composer) and a minimized avatar with its unread badge', () => {
  storage.set('access_token', jwt('me'))
  vi.stubGlobal('window', Object.assign(Object.create(globalThis.window ?? {}), { innerWidth: 1280, addEventListener() {}, removeEventListener() {} }))
  appQueryClient.setQueryData(chatKeys.unread('me'), { counts: { c2: 3 }, synced: { c2: true } })
  openChatWindow('me', 'c2'); minimizeChatWindow('me', 'c2'); openChatWindow('me', 'c1')
  const markup = renderDock()
  expect(markup).toContain('data-chat-window="c1"')
  expect(markup).toMatch(/aria-label="Minimize chat with [^"]+"/)
  expect(markup).toMatch(/aria-label="Open chat with [^"]+ in Messaging"/)
  expect(markup).toMatch(/aria-label="Close chat with [^"]+"/)
  expect(markup).not.toMatch(/call|video|gif/i)
  expect(markup).toContain('data-chat-bubble="c2"')
  expect(markup).toMatch(/data-unread-count="true"[^>]*>3</)
  expect(renderDock('/messaging')).toBe('')
})
