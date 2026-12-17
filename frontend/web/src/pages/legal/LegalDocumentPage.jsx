import { Link } from 'react-router-dom'
import { Card } from '@/shared/ui'
import { ROUTES } from '@/shared/config'

const DRAFT_NOTICE = 'Bản nháp — nội dung pháp lý chính thức sẽ được cập nhật / Draft — official legal text pending'

export function LegalDocumentPage({ title, intro, sections, relatedRoute, relatedTitle }) {
  return (
    <main className="mx-auto min-h-screen max-w-3xl px-5 py-10">
      <Link to={ROUTES.register} className="mb-6 inline-block text-sm text-primary underline">Back to registration</Link>
      <Card className="space-y-6 p-6 sm:p-8">
        <aside role="note" className="rounded-md border border-amber-300 bg-amber-50 px-4 py-3 text-sm font-medium text-amber-900">
          {DRAFT_NOTICE}
        </aside>
        <header>
          <h1 className="text-3xl font-semibold text-stone-900">{title}</h1>
          <p className="mt-3 leading-relaxed text-neutral-700">{intro}</p>
        </header>
        {sections.map(section => <section key={section.heading}>
          <h2 className="text-lg font-semibold text-stone-900">{section.heading}</h2>
          <p className="mt-2 leading-relaxed text-neutral-700">{section.body}</p>
        </section>)}
        <nav aria-label="Related legal pages" className="border-t border-stone-200 pt-4">
          <Link to={relatedRoute} className="text-sm font-medium text-primary underline">Read the {relatedTitle}</Link>
        </nav>
      </Card>
    </main>
  )
}
