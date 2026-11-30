import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import * as accountMode from '@/features/account-mode/model/accountMode'
import { RequestRoleGuard } from '@/features/account-mode/ui/RequestRoleGuard'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })
const render = element => renderToStaticMarkup(<QueryClientProvider client={new QueryClient()}><MemoryRouter>{element}</MemoryRouter></QueryClientProvider>)

test.each(['learner', 'tutor'])('%s can access only its request workspace', mode => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode })
  expect(render(<RequestRoleGuard role={mode}><p>Allowed workspace</p></RequestRoleGuard>)).toContain('Allowed workspace')
  expect(render(<RequestRoleGuard role={mode === 'tutor' ? 'learner' : 'tutor'}><p>Blocked workspace</p></RequestRoleGuard>)).not.toContain('Blocked workspace')
})

test.each(['learner', 'tutor'])('composer request action follows %s workspace permissions', mode => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode })
  const markup = render(<Composer user={{ id: 'dual', name: 'Demo Tutor', initials: 'DT', roles: ['learner', 'tutor'] }} />)
  if (mode === 'tutor') expect(markup).not.toContain('aria-label="Create request"')
  else expect(markup).toContain('aria-label="Create request"')
})
