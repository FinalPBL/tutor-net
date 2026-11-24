import { useEffect } from 'react'
import { verifyMockEmail } from '@/entities/onboarding'
import { useLocation } from 'react-router-dom'
import { getMockScenario } from '@/features/auth-verify/model/mockVerification'
import { useMockVerification } from '@/features/auth-verify/model/useMockVerification'
import { useQuery } from '@tanstack/react-query'
import { verifyEmail } from '@/entities/session'
import { getVerificationErrorStatus } from '@/shared/api'
import { isAuthMockEnabled } from '@/shared/config'
import { VerificationStatus } from './VerificationStatus'

// Identity action tokens are 43-character base64url strings (AuthenticationController.Token).
const VERIFICATION_TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/

// Identity sends `<verification-url>#token=<token>`; `?token=` is accepted as a fallback.
function extractToken(location) {
  for (const part of [location?.hash?.replace(/^#/, ''), location?.search]) {
    if (!part) continue
    const token = new URLSearchParams(part).get('token')
    if (token) return token
  }
  return null
}

export function VerificationResult() {
  const location = useLocation()
  const mocksEnabled = isAuthMockEnabled()
  const token = extractToken(location)
  const hasScenario = new URLSearchParams(location.search).has('scenario')
  const useMock = mocksEnabled && !token && hasScenario
  const wellFormed = typeof token === 'string' && VERIFICATION_TOKEN_PATTERN.test(token)

  const realQuery = useQuery({
    queryKey: ['email-verification', token],
    queryFn: async () => {
      await verifyEmail(token)
      return 'success'
    },
    // Single-use token: never re-send automatically (Strict Mode remounts, focus, reconnect).
    enabled: !useMock && wellFormed,
    retry: false,
    staleTime: Infinity,
    refetchOnMount: false,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
  const mockQuery = useMockVerification(useMock ? getMockScenario(location.search) : null, { enabled: useMock })

  let status
  if (useMock) {
    status = mockQuery.isFetching || mockQuery.isPending ? 'verifying' : mockQuery.isError ? 'failed' : mockQuery.data
  } else if (!wellFormed) {
    // Missing or malformed token: no request is made.
    status = 'invalid'
  } else if (realQuery.isFetching || realQuery.isPending) {
    status = 'verifying'
  } else if (realQuery.isError) {
    status = getVerificationErrorStatus(realQuery.error)
  } else {
    status = realQuery.data
  }

  useEffect(() => {
    if (status === 'success') verifyMockEmail()
  }, [status])

  const candidate = location.state?.email
  const email = typeof candidate === 'string' ? candidate : ''

  return (
    <VerificationStatus
      status={status}
      email={email}
      simulated={useMock}
      onRetry={() => (useMock ? mockQuery : realQuery).refetch()}
    />
  )
}
