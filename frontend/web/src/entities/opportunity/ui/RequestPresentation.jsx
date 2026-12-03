// eslint-disable-next-line no-unused-vars
import React from 'react'
import { BookIcon, GraduationCapIcon, PinIcon, ClockIcon, BriefcaseIcon, CalendarIcon, OfferStatusBadge, RequestStatusBadge } from '@/shared/ui'
import { mergedOfferCaption } from '@/shared/ui/atoms/offerStatusConfig'

// V2 presentation only: callers supply contract-formatted values and retain their own actions.
// `offerStatus` (tutor views): the viewer's offer on this request. Same meaning as the request status →
// one badge with a caption; different → both, the offer one labelled "Your offer".
export function RequestHeading({ title, view, status, onOpen, badge = null, offerStatus = null, titleAs: Title = 'h2' }) {
  const caption = offerStatus ? mergedOfferCaption(status, offerStatus) : null
  return <>
    <div className="flex min-w-0 items-start justify-between gap-3">
      <div aria-label="Request subject and grade" className="flex min-w-0 flex-1 flex-wrap items-center gap-x-4 gap-y-1 text-xs font-medium text-stone-600">
        {view?.subject?.label && <span className="inline-flex min-w-0 items-start gap-1.5"><BookIcon className="h-4 w-4 shrink-0" /><span className="[overflow-wrap:anywhere]">{view.subject.label}</span></span>}
        {view?.grade?.label && <span className="inline-flex min-w-0 items-start gap-1.5"><GraduationCapIcon className="h-4 w-4 shrink-0" /><span className="[overflow-wrap:anywhere]">{view.grade.label}</span></span>}
      </div>
      {/* One row when there is room (request + offer badges), wrapping on narrow cards. */}
      <div data-status-badges className="flex min-w-0 max-w-[75%] flex-wrap items-center justify-end gap-x-2 gap-y-1">
        {caption
          ? <span className="flex flex-col items-end gap-1"><RequestStatusBadge status={status} /><span data-offer-caption className="text-right text-xs text-stone-600">{caption}</span></span>
          : status && <RequestStatusBadge status={status} />}
        {offerStatus && !caption && <span className="inline-flex items-center gap-1.5 whitespace-nowrap text-xs text-stone-500">Your offer <OfferStatusBadge status={offerStatus} requestStatus={status} /></span>}
        {badge}
      </div>
    </div>
    <Title className={`mt-2 min-w-0 whitespace-pre-wrap [overflow-wrap:anywhere] font-semibold leading-snug text-stone-900 ${Title === 'h1' ? 'text-2xl' : 'text-lg'}`}>
      {onOpen ? <button type="button" onClick={onOpen} className="max-w-full rounded-sm text-left hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">{title}</button> : title}
    </Title>
  </>
}

export function RequestMetadata({ view, omitEmpty = false }) {
  const locationMode = [view.location, view.mode].filter(value => value !== null && value !== undefined && value !== '').join(' · ')
  const fields = [
    { label: 'Location and teaching mode', Icon: PinIcon, value: locationMode },
    { label: 'Schedule', Icon: ClockIcon, value: view.schedule },
    { label: 'Fee', Icon: BriefcaseIcon, value: view.fee },
  ]
  return <div aria-label="Request metadata" className="mt-3 flex min-w-0 flex-wrap items-start gap-x-5 gap-y-2 text-sm text-stone-600">
    {fields.filter(({ label, value }) => label === 'Fee' || !omitEmpty || value !== null && value !== undefined && value !== '').map(({ label, Icon, value }) => <span key={label} className="inline-flex min-w-0 max-w-full items-start gap-1.5" aria-label={label}>
      <Icon className="mt-0.5 h-4 w-4 shrink-0 text-stone-400" />
      <span className={`[overflow-wrap:anywhere] ${label === 'Fee' ? 'font-semibold text-stone-900' : ''}`}>{value === 0 ? 0 : value || 'Not specified'}</span>
    </span>)}
  </div>
}

export function RequestFooter({ view, children, compact = false }) {
  return <div className={`${compact ? 'mt-3 pt-2' : 'mt-4 pt-3'} flex min-w-0 flex-wrap items-center justify-between gap-3 border-t border-stone-100`}>
    <span className="inline-flex min-w-0 items-center gap-1.5 text-xs text-stone-500"><CalendarIcon className="h-3.5 w-3.5 shrink-0" /><span className="[overflow-wrap:anywhere]">Posted {view?.created || 'Not specified'}</span></span>
    {children && <div className="flex min-w-0 max-w-full flex-wrap items-center justify-end gap-2 [&>*]:min-w-0 [&>*]:max-w-full [&>div]:flex-wrap">{children}</div>}
  </div>
}
