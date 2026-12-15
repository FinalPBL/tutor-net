// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link, useLocation, useRevalidator, useRouteError } from 'react-router-dom'
import { Card, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { getSafeReturnTo } from '@/pages/login/model/getSafeReturnTo'

function ErrorLayout({ title, message, children }) {
  return <main className="flex min-h-screen items-center justify-center bg-stone-100 p-6"><Card className="w-full max-w-md text-center"><h1 className="text-2xl font-bold text-stone-900">{title}</h1><p className="mt-2 text-sm text-stone-500">{message}</p>{children}</Card></main>
}

export function NotFoundPage() {
  return <ErrorLayout title="Page not found" message="We couldn't find the page you're looking for."><Link to={ROUTES.home}><PillButton variant="solid" className="mt-5">Back to Home</PillButton></Link></ErrorLayout>
}

export function RouterErrorPage() {
  const error = useRouteError()
  return <ErrorLayout title="Something went wrong" message={error?.statusText ?? 'Please reload and try again.'}><PillButton variant="solid" className="mt-5" onClick={() => window.location.reload()}>Reload</PillButton></ErrorLayout>
}

export function OpportunityRouteErrorPage() {
  const error = useRouteError()
  const { revalidate, state } = useRevalidator()
  const location = useLocation()
  const status = error?.status ?? error?.response?.status
  const unauthorized = status === 401 || status === 403
  const notFound = error?.status === 404 || error?.response?.status === 404 || error?.code === 'INVALID_REQUEST_VALUE'
  if (unauthorized) {
    const returnTo = getSafeReturnTo(`${location.pathname}${location.search ?? ''}`)
    return <ErrorLayout title="Your session has expired" message="Sign in again to view this opportunity."><Link to={`${ROUTES.login}?returnTo=${encodeURIComponent(returnTo)}`} replace><PillButton variant="solid" className="mt-5">Sign in</PillButton></Link></ErrorLayout>
  }
  if (notFound) {
    return <ErrorLayout title="Opportunity not found" message="This opportunity may have been removed or the link is invalid."><Link to={ROUTES.home}><PillButton variant="solid" className="mt-5">Back to Home</PillButton></Link></ErrorLayout>
  }
  return <ErrorLayout title="Opportunity unavailable" message="We couldn't load this opportunity right now."><div className="mt-5 flex justify-center gap-3"><PillButton variant="solid" onClick={() => revalidate()} disabled={state === 'loading'}>{state === 'loading' ? 'Retrying…' : 'Try again'}</PillButton><Link to={ROUTES.home}><PillButton variant="outline">Back to Home</PillButton></Link></div></ErrorLayout>
}
