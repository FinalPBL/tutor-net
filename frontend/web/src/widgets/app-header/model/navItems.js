import { BellIcon, BriefcaseIcon, HomeIcon, MessageIcon, UsersIcon } from '@/shared/ui'

export const NAV_IDS = {
  HOME: 'home',
  NETWORK: 'network',
  REQUESTS: 'requests',
  MESSAGING: 'messaging',
  NOTIFICATIONS: 'notifications',
  ME: 'me',
}

export const PRIMARY_NAV = [
  { id: NAV_IDS.HOME, label: 'Home', Icon: HomeIcon },
  { id: NAV_IDS.NETWORK, label: 'My Network', Icon: UsersIcon },
  { id: NAV_IDS.REQUESTS, label: 'Find Requests', Icon: BriefcaseIcon },
]

export const SECONDARY_NAV = [
  { id: NAV_IDS.MESSAGING, label: 'Messaging', Icon: MessageIcon },
  { id: NAV_IDS.NOTIFICATIONS, label: 'Notifications', Icon: BellIcon },
]
