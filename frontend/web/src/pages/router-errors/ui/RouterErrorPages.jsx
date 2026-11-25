import { Link, useRouteError } from 'react-router-dom'
import { Card, PillButton } from '@/shared/ui'
import { ROUTES } from '@/shared/config'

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
