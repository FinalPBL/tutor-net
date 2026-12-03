import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { LoginForm } from '@/features/auth-login/ui/LoginForm'
import { RegisterForm } from '@/features/auth-register/ui/RegisterForm'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { PostPhoto } from '@/widgets/home-feed/ui/PostPhoto'
import { ConversationSearch } from '@/pages/messaging/ui/ConversationSearch'
import { FormActions, Dialog } from '@/shared/ui'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

test('post image is bounded at 480px and the existing URL can be viewed in full', () => {
  const markup = renderToStaticMarkup(<PostPhoto src="/signed-photo" />)
  expect(markup).toContain('max-h-[30rem]')
  expect(markup).toContain('href="/signed-photo"')
  expect(markup).toContain('target="_blank"')
  expect(markup).toContain('rel="noopener noreferrer"')
  expect(markup).toContain('View full image')
})
test('conversation search explains why it is disabled when Messaging is not configured', () => {
  const markup = renderToStaticMarkup(<ConversationSearch value="" onChange={() => {}} disabled unavailable />)
  expect(markup).toMatch(/<input[^>]*disabled=""/)
  expect(markup).toContain('aria-describedby="conversation-search-help"')
  expect(markup).toContain('id="conversation-search-help"')
  expect(markup).not.toContain('No conversations')
})
test('form actions use the established radius and submitting/disabled states', () => {
  const markup = renderToStaticMarkup(<FormActions primaryLabel="Continue" isSubmitting onSkip={() => {}} />)
  expect(markup).toContain('rounded-lg')
  expect(markup).not.toContain('rounded-full')
  expect(markup).toContain('Submitting…')
  expect(markup.match(/disabled=""/g)).toHaveLength(2)
})
test('a closed dialog with footer stays hidden instead of being exposed by display:flex', () => {
  const markup = renderToStaticMarkup(<Dialog open={false} title="Closed" onClose={() => {}} footer={<button>Done</button>}>Content</Dialog>)
  expect(markup).toMatch(/<dialog[^>]*hidden=""/)
})

test.each([LoginForm, RegisterForm])('unsupported Google sign-in stays disabled and is explained', Form => {
  const markup = renderToStaticMarkup(<QueryClientProvider client={new QueryClient()}><MemoryRouter><Form /></MemoryRouter></QueryClientProvider>)
  const button = [...markup.matchAll(/<button[\s\S]*?<\/button>/g)].map(match => match[0]).find(html => html.includes('Continue with Google'))
  expect(button).toContain('disabled=""')
  expect(markup).toContain('Google sign-in is not available yet.')
})
