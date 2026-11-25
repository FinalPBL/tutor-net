import { GRADES, SUBJECTS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { Badge, BookIcon, BriefcaseIcon, ClockIcon, Dialog, FileIcon, GraduationCapIcon, HomeIcon, PillButton, PinIcon, UsersIcon } from '@/shared/ui'
import { formatOpportunityTitle, formatPreferredTimes, formatPriceRange, formatTeachingMode } from '@/shared/utils'

const cleanText = value => typeof value === 'string' ? value.replace(/Â(?=[\u00a0·])/g, '') : value

export function RequestDetailsModal({ request, onClose, onEdit }) {
  const createdAt = request.createdAt != null ? new Date(request.createdAt) : null
  const details = [
    ['Subject', BookIcon, SUBJECTS.find(subject => subject.id === request.subjectId)?.name ?? request.subjectId],
    ['Grade', GraduationCapIcon, GRADES.find(grade => grade.id === request.gradeId)?.name ?? request.gradeId],
    ['Teaching mode', HomeIcon, formatTeachingMode(request.teachingMode)],
    ['Location', PinIcon, request.location],
    ['Budget', BriefcaseIcon, request.rate ? formatPriceRange(request.rate, { compact: false }) : null],
    ['Preferred schedule', ClockIcon, request.preferredTimes?.length ? formatPreferredTimes(request.preferredTimes) : null],
    ['Created', FileIcon, createdAt && !Number.isNaN(createdAt.getTime()) ? createdAt.toLocaleString('en-GB') : null],
    ['Posted by', UsersIcon, request.poster?.name],
    ['Applicants (total)', UsersIcon, request.applicantCount],
  ]

  return (
    <Dialog open title="Request details" onClose={onClose} closeOnBackdrop lockScroll footer={
      <div className="flex flex-wrap justify-end gap-2">
        <PillButton onClick={onClose}>Close</PillButton>
        {request.status === OPPORTUNITY_STATUS.OPEN && onEdit && <PillButton variant="solid" onClick={onEdit}>Edit Request</PillButton>}
      </div>
    }>
      <div className="mb-4 space-y-2">
        <Badge>{request.status}</Badge>
        <h3 className="break-words text-xl font-semibold leading-snug text-stone-900">{formatOpportunityTitle(cleanText(request.title))}</h3>
      </div>
      <dl className="grid gap-x-5 gap-y-3 text-sm sm:grid-cols-2">
        {details.map(([label, Icon, value]) => (
          <div key={label} className="min-w-0">
            <dt className="flex items-center gap-2 text-xs text-stone-500"><Icon className="h-4 w-4 shrink-0" />{label}</dt>
            <dd className="mt-1 pl-6 whitespace-pre-wrap break-words font-medium text-stone-800">{cleanText(value) ?? 'Not specified'}</dd>
          </div>
        ))}
      </dl>
      <section className="mt-4 rounded-lg bg-stone-50 p-3">
        <h3 className="text-sm font-semibold text-stone-900">Description</h3>
        <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{cleanText(request.description) || 'No description provided.'}</p>
      </section>
    </Dialog>
  )
}
