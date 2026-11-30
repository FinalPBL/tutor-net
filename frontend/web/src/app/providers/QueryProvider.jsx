import { QueryClientProvider } from '@tanstack/react-query'
import { queryClient } from '@/shared/api/queryClient'
import { bindProfileSession } from '@/entities/profile'
import { bindMarketplaceSession } from '@/entities/opportunity'
import { bindSocialSession } from '@/entities/post'

// Sign-in, sign-out and account switches in another tab drop user-scoped Profile,
// Marketplace and Social Content data.
bindProfileSession(queryClient)
bindMarketplaceSession(queryClient)
bindSocialSession(queryClient)

export function QueryProvider({ children }) {
  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
}
