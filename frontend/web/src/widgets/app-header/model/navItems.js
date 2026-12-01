import { BellIcon, BookIcon, BriefcaseIcon, FileIcon, GraduationCapIcon, HomeIcon, MessageIcon, UsersIcon } from '@/shared/ui'

export const NAV_IDS = {
  HOME: 'home',
  NETWORK: 'network',
  REQUESTS: 'requests',
  MY_APPLICATIONS: 'my-applications',
  MY_LEARNING: 'my-learning',
  MY_TEACHING: 'my-teaching',
  // Reserved for future routes — not rendered until pages exist:
  FIND_TUTORS: 'find-tutors',
  MY_REQUESTS: 'my-requests',
  MESSAGING: 'messaging',
  NOTIFICATIONS: 'notifications',
  ME: 'me',
}

export const TUTOR_PRIMARY_NAV = [
  { id: NAV_IDS.HOME,            label: 'Home',              Icon: HomeIcon },
  { id: NAV_IDS.NETWORK,         label: 'My Network',        Icon: UsersIcon },
  { id: NAV_IDS.REQUESTS,        label: 'Find Requests',     Icon: BriefcaseIcon },
  { id: NAV_IDS.MY_APPLICATIONS, label: 'Your Applications', Icon: FileIcon },
  { id: NAV_IDS.MY_TEACHING,     label: 'My Teaching',       Icon: GraduationCapIcon },
]

// Learner request management and tutor discovery use separate workspaces.
export const LEARNER_PRIMARY_NAV = [
  { id: NAV_IDS.HOME,        label: 'Home',        Icon: HomeIcon },
  { id: NAV_IDS.NETWORK,     label: 'My Network',  Icon: UsersIcon },
  { id: NAV_IDS.MY_REQUESTS, label: 'My Requests', Icon: FileIcon },
  { id: NAV_IDS.MY_LEARNING, label: 'My Learning', Icon: BookIcon },
]

// Backward-compatible alias — existing tutor-facing consumers import PRIMARY_NAV.
export const PRIMARY_NAV = TUTOR_PRIMARY_NAV

export const SECONDARY_NAV = [
  { id: NAV_IDS.MESSAGING,     label: 'Messaging',      Icon: MessageIcon },
  { id: NAV_IDS.NOTIFICATIONS, label: 'Notifications',  Icon: BellIcon },
]
