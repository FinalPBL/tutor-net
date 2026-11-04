import { AvatarUploader, TextAreaField, TextField, PillButton, FormActions } from '@/shared/ui'
import { useTutorProfileForm } from '@/features/tutor-profile-setup/model/useTutorProfileForm.js'
import { BIO_MAX_LENGTH, TEXTAREA_ROWS, PRIMARY_ACTION_LABEL } from '@/features/tutor-profile-setup/model/constants.js'
import { TutorRequiredFields } from '@/features/tutor-profile-setup/ui/TutorRequiredFields.jsx'

export function TutorProfileForm({ onSuccess, primaryLabel = PRIMARY_ACTION_LABEL, initialValues, onValuesChange, onSaveDraft, onCancel, application = false, busy = false }) {
  const model = useTutorProfileForm(onSuccess, initialValues, onValuesChange)
  return (
    <form
      noValidate
      onSubmit={model.handleSubmit}
      className="tutor-form-presentation flex w-full flex-col"
    >

      <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">
        Set up your tutor profile
      </h2>

      <p className="mb-6 mt-2 text-sm leading-relaxed text-neutral-600">
        Tell learners a little about how you teach.
      </p>

      <fieldset disabled={busy} className="contents">
      <section className="tutor-form-section mb-5 grid gap-4 sm:grid-cols-2" aria-label="Basic information">
        <h3 className="text-base font-semibold sm:col-span-2">Basic information</h3>
        {application && <>
        <p className="text-xs leading-relaxed text-neutral-600 sm:col-span-2">Required teaching fields are marked *.</p>
        <TextField id="application-fullName" label="Full name" required value={model.extra.fullName} onChange={event => model.setExtra(current => ({ ...current, fullName: event.target.value }))} />
        <TextField id="application-location" label="Location" required value={model.extra.location} onChange={event => model.setExtra(current => ({ ...current, location: event.target.value }))} />
        </>}
        <section aria-label="Profile photo" className="tutor-photo-section border-t border-stone-200 pt-4 sm:col-span-2"><AvatarUploader id="tutorAvatar" file={model.photo} onChange={model.setPhoto} /></section>
      </section>
      <section aria-label="Bio" className="tutor-form-section tutor-bio-section mb-5">
        <TextAreaField id="bio" label="Bio (optional)" rows={TEXTAREA_ROWS} maxLength={BIO_MAX_LENGTH} value={model.bio} onChange={(event) => model.setBio(event.target.value)} placeholder="Tell learners about your teaching style, strengths, and experience..." />

        <div className="mt-1 flex justify-between text-xs text-neutral-600">
          <span>Keep it short and helpful</span>
          <span>{model.bio.length}/{BIO_MAX_LENGTH}</span>
        </div>
      </section>

      <section aria-label="Teaching information" className="tutor-form-section mb-5">
      <h3 className="mb-4 text-base font-semibold">Teaching information</h3>
      <TutorRequiredFields model={model} />
      </section>
      {application && <details className="mb-6 rounded-xl border border-neutral-200 p-4">
        <summary className="cursor-pointer font-medium focus-visible:outline-2 focus-visible:outline-primary">Qualifications and preferences (optional)</summary>
        <div className="mt-5 grid gap-4 sm:grid-cols-2">{[['education', 'Education'], ['certifications', 'Certifications'], ['achievements', 'Relevant achievements'], ['availability', 'Availability'], ['hourlyRate', 'Expected hourly rate (VND)']].map(([key, label]) =>
          <TextField key={key} id={`application-${key}`} label={label} type={key === 'hourlyRate' ? 'number' : 'text'} min={key === 'hourlyRate' ? 0 : undefined} maxLength={500} value={model.extra[key]} onChange={event => model.setExtra(current => ({ ...current, [key]: event.target.value }))} />
        )}</div>
      </details>}
      </fieldset>
      <div
        className="mb-6 flex items-start gap-2 text-sm leading-relaxed text-neutral-600"
      >
        <span aria-hidden="true" className="font-bold text-primary">ⓘ</span>
        <p>You can add certificates, work experience, and hourly rates later
        from your profile.</p>
      </div>

      <div>{model.error && <p role="alert" className="mb-4 text-sm text-red-600">{model.error}</p>}
        {application ? <div className="tutor-form-actions flex flex-col gap-2 border-t border-stone-200 pt-5 sm:flex-row sm:flex-wrap sm:gap-3">
          <PillButton disabled={busy} onClick={() => onSaveDraft?.(model.values)}>Save Draft</PillButton>
          <PillButton className="tutor-cancel-action" disabled={busy} onClick={onCancel}>Cancel</PillButton>
          <PillButton type="submit" variant="solid" disabled={busy}>{busy ? 'Submitting…' : primaryLabel}</PillButton>
        </div> : <FormActions primaryLabel={primaryLabel} onSkip={model.handleSkip} />}</div>
    </form>
  )
}
