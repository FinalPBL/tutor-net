import logo from '@/shared/assets/logo.png'

export function AuthLayout({ children, step, totalSteps, headline, description, footer, className = '', showProgress = true }) {
  return (
    <div className={`grid min-h-screen gap-4 p-3 lg:grid-cols-[minmax(360px,1fr)_2fr] lg:p-5 ${className}`}>
      <aside className="relative hidden overflow-hidden rounded-2xl bg-primary p-10 text-white lg:sticky lg:top-5 lg:flex lg:h-[calc(100dvh-2.5rem)] lg:flex-col lg:justify-between lg:self-start">
        <div aria-hidden="true" className="absolute -bottom-24 -right-24 size-80 rounded-full bg-primary-dark" />
        <div className="relative flex items-center gap-3 text-lg font-medium">
          <img src={logo} alt="" className="size-9 rounded-lg bg-white p-1" />TutorNET
        </div>
        <div className="relative my-8">
          {showProgress && <><div aria-hidden="true" className="mb-8 flex gap-2">
            {Array.from({ length: totalSteps }, (_, index) => <span key={index} className={`h-2 w-10 rounded-full ${index < step ? 'bg-white' : 'bg-white/30'}`} />)}
          </div>
          <p className="mb-3 text-sm font-medium text-white/80">Step {step} of {totalSteps}</p></>}
          <h2 className="mb-5 max-w-sm text-4xl font-semibold leading-tight">{headline}</h2>
          <p className="max-w-sm text-base leading-relaxed text-white/90">{description}</p>
        </div>
        <p className="relative max-w-sm text-sm leading-relaxed text-white/90">{footer}</p>
      </aside>
      <main className="min-w-0 rounded-2xl border border-neutral-200 bg-white px-5 py-10 pb-16 lg:px-10">
        <div className="mx-auto w-full max-w-[560px]">
          <div className="mb-8 flex items-center gap-3 text-lg font-medium text-primary lg:hidden"><img src={logo} alt="" className="size-9" />TutorNET</div>
          {showProgress && <p className="mb-2 text-xs font-medium text-neutral-600">Step {step}/{totalSteps}</p>}
          {children}
        </div>
      </main>
    </div>
  )
}
