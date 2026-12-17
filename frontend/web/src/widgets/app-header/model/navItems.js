import { BellIcon, BriefcaseIcon, ClockIcon, FileIcon, HomeIcon, MessageIcon, UsersIcon } from '@/shared/ui'

export const NAV_IDS = {
  HOME: 'home',
  NETWORK: 'network',
  REQUESTS: 'requests',
  MY_APPLICATIONS: 'my-applications',
  // Reserved for future routes — not rendered until pages exist:
  FIND_TUTORS: 'find-tutors',
  MY_REQUESTS: 'my-requests',
  MESSAGING: 'messaging',
  NOTIFICATIONS: 'notifications',
  SESSIONS: 'sessions',
  ME: 'me',
}

export const TUTOR_PRIMARY_NAV = [
  { id: NAV_IDS.HOME,            label: 'Home',              Icon: HomeIcon },
  { id: NAV_IDS.NETWORK,         label: 'My Network',        Icon: UsersIcon },
  { id: NAV_IDS.REQUESTS,        label: 'Find Requests',     Icon: BriefcaseIcon },
  { id: NAV_IDS.MY_APPLICATIONS, label: 'Your Applications', Icon: FileIcon },
]

// Learner request management and tutor discovery use separate workspaces.
export const LEARNER_PRIMARY_NAV = [
  { id: NAV_IDS.HOME,        label: 'Home',        Icon: HomeIcon },
  { id: NAV_IDS.NETWORK,     label: 'My Network',  Icon: UsersIcon },
  { id: NAV_IDS.MY_REQUESTS, label: 'My Requests', Icon: FileIcon },
]

// Backward-compatible alias — existing tutor-facing consumers import PRIMARY_NAV.
export const PRIMARY_NAV = TUTOR_PRIMARY_NAV

export const SECONDARY_NAV = [
  { id: NAV_IDS.SESSIONS,       label: 'Sessions',       Icon: ClockIcon },
  { id: NAV_IDS.MESSAGING,     label: 'Messaging',      Icon: MessageIcon },
  { id: NAV_IDS.NOTIFICATIONS, label: 'Notifications',  Icon: BellIcon },
]
