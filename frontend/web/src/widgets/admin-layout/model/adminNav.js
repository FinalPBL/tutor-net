import { ROUTES } from '@/shared/config'

export const ADMIN_NAV = Object.freeze([
  { section: 'Accounts', items: [{ to: ROUTES.admin.users, label: 'Users' }, { to: ROUTES.admin.roles, label: 'Roles & permissions' }] },
  { section: 'Verification', items: [{ to: ROUTES.admin.tutors, label: 'Tutor verification' }, { to: ROUTES.admin.certificates, label: 'Certificates' }] },
  { section: 'Catalog', items: [{ to: ROUTES.admin.subjects, label: 'Subjects' }, { to: ROUTES.admin.grades, label: 'Grades' }, { to: ROUTES.admin.skills, label: 'Skills' }] },
  { section: 'Content', items: [{ to: ROUTES.admin.moderation, label: 'Moderation' }] },
])
