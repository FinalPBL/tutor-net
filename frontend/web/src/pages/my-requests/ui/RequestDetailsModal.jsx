import { Badge, BookIcon, BriefcaseIcon, ClockIcon, Dialog, FileIcon, GraduationCapIcon, HomeIcon, PillButton, PinIcon } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'

// Details of one Marketplace opportunity (Backend data only). No edit action: editing real
// requests is not integrated yet, and the local editor must never touch them.
export function RequestDetailsModal({ request, view, onClose }) {
  const details = [
    ['Subject', BookIcon, view.subject.label],
    ['Grade', GraduationCapIcon, view.grade.label],
    ['Teaching mode', HomeIcon, view.mode],
    ['Location', PinIcon, view.location],
    ['Fee', BriefcaseIcon, view.fee],
    ['Preferred schedule', ClockIcon, view.schedule],
    ['Created', FileIcon, view.created],
  ]
  return (
    <Dialog open title="Request details" onClose={onClose} closeOnBackdrop lockScroll footer={
      <div className="flex flex-wrap justify-end gap-2"><PillButton onClick={onClose}>Close</PillButton></div>
    }>
      <div className="mb-4 space-y-2">
        <Badge>{view.status}</Badge>
        <h3 className="break-words text-xl font-semibold leading-snug text-stone-900">{formatOpportunityTitle(request.title)}</h3>
      </div>
      <dl className="grid gap-x-5 gap-y-3 text-sm sm:grid-cols-2">
        {details.map(([label, Icon, value]) => (
          <div key={label} className="min-w-0">
            <dt className="flex items-center gap-2 text-xs text-stone-500"><Icon className="h-4 w-4 shrink-0" />{label}</dt>
            <dd className="mt-1 pl-6 whitespace-pre-wrap break-words font-medium text-stone-800">{value ?? 'Not specified'}</dd>
          </div>
        ))}
      </dl>
      <section className="mt-4 rounded-lg bg-stone-50 p-3">
        <h3 className="text-sm font-semibold text-stone-900">Description</h3>
        <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{request.description || 'No description provided.'}</p>
      </section>
    </Dialog>
  )
}
