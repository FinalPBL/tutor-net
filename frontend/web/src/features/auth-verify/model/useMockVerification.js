import { useQuery } from '@tanstack/react-query'
import { mockVerify } from './mockVerification'

export function useMockVerification(scenario) {
  return useQuery({
    queryKey: ['mock-email-verification', scenario],
    queryFn: () => mockVerify(scenario),
    retry: false,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    gcTime: 0,
  })
}
