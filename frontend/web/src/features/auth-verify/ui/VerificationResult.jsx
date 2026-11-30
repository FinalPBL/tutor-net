import { useLocation } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { confirmEmailChange, isLoggedIn, logout, verifyEmail } from '@/entities/session'
import { getProblemCode, getVerificationErrorStatus } from '@/shared/api'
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
  const wellFormed = typeof token === 'string' && VERIFICATION_TOKEN_PATTERN.test(token)

  const realQuery = useQuery({
    queryKey: ['email-verification', token],
    queryFn: async () => {
      try {
        await verifyEmail(token)
        return 'success'
      } catch (error) {
        // Identity sends the email-change link to the same page as the verification link. A token
        // that is not a verification token is tried once as an email-change confirmation, which
        // needs the signed-in session; confirming it signs out every session.
        if (getProblemCode(error) !== 'INVALID_TOKEN' || !isLoggedIn()) throw error
        await confirmEmailChange(token)
        await logout()
        return 'email-changed'
      }
    },
    // Single-use token: never re-send automatically (Strict Mode remounts, focus, reconnect).
    enabled: wellFormed,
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
      email={email}
      onRetry={() => realQuery.refetch()}
    />
  )
}
