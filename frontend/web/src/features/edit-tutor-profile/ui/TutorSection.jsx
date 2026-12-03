import { ProfileSection } from '@/shared/ui'

export const TutorSection = ProfileSection

export function TutorFields({ fields }) {
  return <dl className="grid gap-x-4 gap-y-3 text-sm sm:grid-cols-2">{fields.map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-xs text-stone-500">{label}</dt><dd className="mt-1 whitespace-pre-wrap break-words text-stone-800">{value === 0 ? 0 : value || 'Not added yet'}</dd></div>)}</dl>
}

export function QueryNotice({ notice, error }) {
  return <div aria-live="polite">
    {notice && <p role="status" className="mt-3 text-sm text-primary">{notice}</p>}
    {error && <p role="alert" className="mt-3 text-sm text-red-600">{error}</p>}
  </div>
}
