import { useQuery } from '@tanstack/react-query'
import { mockVerify } from './mockVerification'

export function useMockVerification(scenario, { enabled = true } = {}) {
  return useQuery({
    queryKey: ['mock-email-verification', scenario],
    queryFn: () => mockVerify(scenario),
    enabled,
    retry: false,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    gcTime: 0,
  })
}
