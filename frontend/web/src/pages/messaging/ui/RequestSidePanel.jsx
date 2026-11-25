import { Link } from 'react-router-dom'
import { getAcceptedOffer, getApplicantCount, getApplication, getApplications, useOffers } from '@/entities/opportunity'
import { Avatar, Dialog, OfferStatusBadge, OpportunityStatusLabel } from '@/shared/ui'
import { SUBJECTS, GRADES } from '@/shared/constants'
import { formatPriceRange, formatPreferredTimes, formatTeachingMode } from '@/shared/utils'
import { ROUTES } from '@/shared/config'

export function RequestSidePanel({ post, onClose, conversationId }) {
  const applications = useOffers(getApplications())
  const request = post?.request
  const offer = request && getApplication(request.id, applications)
  const subject = SUBJECTS.find(item => item.id === request?.subjectId)?.name
  const grade = GRADES.find(item => item.id === request?.gradeId)?.name
  const details = request ? [
    ['Subject', subject], ['Grade', grade], ['Location', request.location],
    ['Teaching mode', request.teachingMode && formatTeachingMode(request.teachingMode)],
    ['Preferred schedule', request.preferredTimes?.length ? formatPreferredTimes(request.preferredTimes) : null],
    ['Parent’s budget', request.rate && formatPriceRange(request.rate)],
    ['Accepted offer', getAcceptedOffer(request.id, applications)?.rate && formatPriceRange(getAcceptedOffer(request.id, applications).rate)],
    ['Applicants (total)', request.applicantCount != null ? getApplicantCount(request, applications) : null],
  ].filter(([, value]) => value != null && value !== '') : []
  return <Dialog open title="Tutoring request" onClose={onClose} className="messaging-request-panel">
    {request ? <article data-request-id={request.id}>
      <div className="messaging-panel-summary">
        {request.status && <p className="text-xs font-medium text-stone-600"><OpportunityStatusLabel status={request.status} /></p>}
        {request.title && <h3 className="mt-2 text-lg font-semibold">{request.title}</h3>}
        {post.author?.name && <div className="mt-4 flex items-center gap-3">
          <Avatar initials={post.author.initials} size="sm" />
          <div><p className="text-xs text-stone-600">Posted by</p><p className="text-sm font-semibold">{post.author.name}</p></div>
        </div>}
      </div>
      <dl className="messaging-panel-details">{details.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
        {offer?.status && <div><dt>Your application</dt><dd><OfferStatusBadge status={offer.status} /></dd></div>}
      </dl>
      {request.description && <p className="mt-4 whitespace-pre-wrap text-sm text-stone-700">{request.description}</p>}
      <Link className="messaging-panel-full" to={ROUTES.opportunityDetail(request.id)} state={{ origin: 'messaging', conversationId }}>Open full details ↗</Link>
    </article> : <div className="messaging-panel-unavailable"><h3 className="text-lg font-semibold">Request unavailable</h3><p className="mt-2 text-sm text-stone-600">This tutoring request is no longer available. You can continue your conversation.</p></div>}
  </Dialog>
}
