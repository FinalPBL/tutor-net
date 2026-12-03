import { Dialog, PillButton } from '@/shared/ui'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'

export function RequestDetailsModal({ request, view, onClose }) {
  return <Dialog open title="Request details" onClose={onClose} closeOnBackdrop lockScroll footer={
    <div className="flex flex-wrap justify-end gap-2"><PillButton onClick={onClose}>Close</PillButton></div>
  }>
    <RequestHeading view={view} title={request.title} status={request.status} titleAs="h3" />
    <RequestMetadata view={view} />
    <RequestFooter view={view} />
    <section className="mt-4 border-t border-stone-100 pt-3">
      <h3 className="text-sm font-semibold text-stone-900">Description</h3>
      <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{request.description || 'No description provided.'}</p>
    </section>
  </Dialog>
}
