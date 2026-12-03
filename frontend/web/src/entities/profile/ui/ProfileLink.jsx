import { Link } from 'react-router-dom'
import { profilePathFor } from '@/entities/profile/model/profilePath'

// The one way to open another person's profile (My Learning, My Teaching, My Requests, Find
// Requests, Opportunity Detail). Always offered: whether the profile can be shown is decided by the
// Profile Service on the profile page, which reports a 404 itself (BE-034). Never hidden because a
// name could not be loaded.

const VARIANTS = {
  pill: 'inline-flex items-center rounded-full border border-primary px-3 py-1 text-sm font-semibold text-primary hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary',
  text: 'rounded-sm font-semibold text-primary underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary',
}

export function ProfileLink({ userId, kind, children = 'View Profile', variant = 'pill', className }) {
  if (!userId) return null
  return <Link to={profilePathFor(userId, kind)} data-profile-link={kind} className={className ?? VARIANTS[variant]}>{children}</Link>
}
