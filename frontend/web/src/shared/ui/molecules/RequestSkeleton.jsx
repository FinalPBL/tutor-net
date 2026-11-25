import { Card } from '@/shared/ui/atoms/Card'

const SKELETON_COUNT = 3

export function RequestSkeleton({ variant = 'list' }) {
  return (
    <div role="status" aria-label="Loading request" className="space-y-3">
      <span className="sr-only">Loading request…</span>
      {Array.from({ length: variant === 'detail' ? 1 : SKELETON_COUNT }, (_, index) => (
        <Card key={index} className={`animate-pulse bg-stone-50 ${variant === 'detail' ? 'min-h-96' : 'h-36'}`}>
          <div className="h-4 w-1/3 rounded bg-stone-200" />
          <div className="mt-5 h-6 w-3/4 rounded bg-stone-200" />
          <div className="mt-4 h-4 w-1/2 rounded bg-stone-200" />
        </Card>
      ))}
    </div>
  )
}
