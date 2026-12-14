// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { Card, PostHeader } from '@/shared/ui'

function detailRows(request) {
  return [
    ['Subject', request.subjectName],
    ['Grade', request.gradeName],
    ['Teaching mode', request.teachingMode],
    ['Location', request.locationSummary],
    ['Sessions per week', request.sessionsPerWeek],
    ['Budget', request.feeSummary],
  ].filter(([, value]) => value != null && value !== '')
}

export function RemoteOpportunityCard({ post }) {
  const request = post.request
  const rows = detailRows(request)
  return (
    <Card as="article" className="overflow-hidden" data-feed-opportunity-card>
      <PostHeader variant="list" author={post.author} showSave={false} />
      <div className="border-t border-stone-200 px-5 py-4">
        <Link
          to={ROUTES.opportunityDetail(request.id)}
          state={{ origin: 'home' }}
          className="text-left text-lg font-semibold text-stone-900 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
        >
          {request.title}
        </Link>
        {request.description && <p className="mt-2 text-sm leading-relaxed text-stone-700">{request.description}</p>}
        {rows.length > 0 && <dl className="mt-4 grid gap-2 text-sm text-stone-600 sm:grid-cols-2">
          {rows.map(([label, value]) => <div key={label} className="flex min-w-0 justify-between gap-3"><dt>{label}</dt><dd className="truncate text-right text-stone-800">{value}</dd></div>)}
        </dl>}
      </div>
    </Card>
  )
}
