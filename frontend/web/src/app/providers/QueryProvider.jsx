import { QueryClientProvider } from '@tanstack/react-query'
import { queryClient } from '@/shared/api/queryClient'
import { bindProfileSession } from '@/entities/profile'

// Sign-in, sign-out and account switches in another tab drop user-scoped Profile data.
bindProfileSession(queryClient)

export function QueryProvider({ children }) {
  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
}
