import { QueryClient } from '@tanstack/react-query'

// The application's single TanStack Query client. User-scoped hooks pass it explicitly, so
// the session reset (entities/profile bindProfileSession) always targets the same cache.
export const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: 1, refetchOnWindowFocus: false } },
})
