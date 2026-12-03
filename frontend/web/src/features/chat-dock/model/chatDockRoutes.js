import { ROUTES } from '@/shared/config'

// The Messaging page has its own full chat, and the admin console is not a messaging surface.
export const chatDockAllowed = pathname => !pathname.startsWith(ROUTES.messaging) && !pathname.startsWith(ROUTES.admin.root)
