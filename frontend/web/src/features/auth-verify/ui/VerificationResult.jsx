import { useEffect } from 'react'
import { verifyMockEmail } from '@/entities/onboarding'
import { useLocation } from 'react-router-dom'
import { getMockScenario } from '@/features/auth-verify/model/mockVerification'
import { useMockVerification } from '@/features/auth-verify/model/useMockVerification'
import { VerificationStatus } from './VerificationStatus'

export function VerificationResult() {
  const location = useLocation()
  const scenario = getMockScenario(location.search)
  const verification = useMockVerification(scenario)
  const status = verification.isFetching || verification.isPending ? 'verifying'
    : verification.isError ? 'failed' : verification.data
  useEffect(() => { if (status === 'success') verifyMockEmail() }, [status])
  const candidate = location.state?.email
  const email = typeof candidate === 'string' ? candidate : ''

  return <VerificationStatus status={status} email={email} onRetry={() => verification.refetch()} />
}
