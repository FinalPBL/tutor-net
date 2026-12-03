import { QueryClientProvider } from '@tanstack/react-query'
import { queryClient } from '@/shared/api/queryClient'
import { bindProfileSession } from '@/entities/profile'
import { bindMarketplaceSession } from '@/entities/opportunity'
import { bindSocialSession } from '@/entities/post'
import { bindNotificationSession } from '@/entities/notification'
import { bindAdminSession } from '@/entities/admin'
import { bindChatSession } from '@/entities/chat'

// Sign-in, sign-out and account switches in another tab drop user-scoped Profile,
// Marketplace, Social Content, Notification and chat data (chat also stops its listeners and signs
// out of Firebase).
bindProfileSession(queryClient)
bindMarketplaceSession(queryClient)
bindSocialSession(queryClient)
bindNotificationSession(queryClient)
bindAdminSession(queryClient)
bindChatSession(queryClient)

export function QueryProvider({ children }) {
  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
}
