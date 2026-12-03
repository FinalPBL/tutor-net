import { useLocation } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { verifyEmail, confirmEmailChange, isLoggedIn } from '@/entities/session'
import { getVerificationErrorStatus } from '@/shared/api'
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
  const token = extractToken(location)
  const emailChange = new URLSearchParams(location.hash.replace(/^#/, '')).get('purpose') === 'CHANGE_EMAIL'
  const needsLogin = emailChange && !isLoggedIn()
  const wellFormed = typeof token === 'string' && VERIFICATION_TOKEN_PATTERN.test(token)

  const realQuery = useQuery({
    queryKey: ['email-verification', emailChange, token],
    queryFn: async () => {
      await (emailChange ? confirmEmailChange(token) : verifyEmail(token))
      return 'success'
    },
    // Single-use token: never re-send automatically (Strict Mode remounts, focus, reconnect).
    enabled: wellFormed && !needsLogin,
    retry: false,
    staleTime: Infinity,
    refetchOnMount: false,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  let status
  if (!wellFormed) {
    // Missing or malformed token: no request is made.
    status = 'invalid'
  } else if (needsLogin && realQuery.data !== 'success') {
    status = 'login-required'
  } else if (realQuery.isFetching || realQuery.isPending) {
    status = 'verifying'
  } else if (realQuery.isError) {
    status = getVerificationErrorStatus(realQuery.error)
  } else {
    status = realQuery.data
  }

  const candidate = location.state?.email
  const email = typeof candidate === 'string' ? candidate : ''

  return (
    <VerificationStatus
      status={status}
      emailChange={emailChange}
      email={email}
      onRetry={() => realQuery.refetch()}
    />
  )
}
