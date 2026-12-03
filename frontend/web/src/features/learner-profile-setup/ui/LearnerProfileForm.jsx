import { useState } from 'react'
import { AvatarUploader, TextAreaField, FormActions } from '@/shared/ui'
import { useLearnerProfileForm } from '@/features/learner-profile-setup/model/useLearnerProfileForm.js'
import { TEXTAREA_ROWS, PRIMARY_ACTION_LABEL, UNSUPPORTED_HINT } from '@/features/learner-profile-setup/model/constants.js'
import { LearnerRequiredFields } from '@/features/learner-profile-setup/ui/LearnerRequiredFields.jsx'

// `validatePhoto` adds the storage service's checks; `serverFieldErrors` shows Backend field
// errors inline (grade, location, photo).
export function LearnerProfileForm({ onSuccess, initialValues, onValuesChange, locations, isSubmitting = false, serverError = '', serverFieldErrors = {}, notice = null, validatePhoto }) {
  const locationIds = locations?.options && !locations.pending && !locations.error ? locations.options.map(option => option.id) : undefined
  const model = useLearnerProfileForm(onSuccess, initialValues, onValuesChange, { locationIds })
  const errors = { ...serverFieldErrors, ...model.fieldErrors }
  // While a chosen photo is being checked, the form waits (no submit without the photo).
  const [checkingPhoto, setCheckingPhoto] = useState(false)
  const busy = isSubmitting || checkingPhoto
  return (
    <form
      noValidate
      onSubmit={event => { if (busy) { event.preventDefault(); return } model.handleSubmit(event) }}
      aria-busy={busy}
      className="flex w-full flex-col"
    >
      <div className="mb-4">

        <h1 className="text-2xl font-semibold tracking-tight text-stone-900">
          Set up your learner profile
        </h1>

        <p className="mt-2 text-sm leading-relaxed text-neutral-600">
          Help TutorNET understand what you want to learn.
        </p>
      </div>

      <AvatarUploader id="learnerAvatar" file={model.photo} onChange={model.setPhoto} validate={validatePhoto} serverError={serverFieldErrors.photo} onPendingChange={setCheckingPhoto} />
      <LearnerRequiredFields model={model} locations={locations} errors={errors} />
      <div className="mb-4">
        <TextAreaField id="learningGoal" label="Learning goal (optional)" rows={TEXTAREA_ROWS} value="" readOnly disabled hint={UNSUPPORTED_HINT} placeholder="For example: improve Grade 9 Math, prepare for an exam, or strengthen English speaking..." />
      </div>

      <div className="mt-3">{(model.error || serverError) && <p role="alert" className="mb-4 text-sm text-red-600">{model.error || serverError}</p>}
        {notice && <p role="status" className="mb-4 text-sm text-primary">{notice}</p>}
        <FormActions primaryLabel={PRIMARY_ACTION_LABEL} isSubmitting={busy} onSkip={() => { if (!busy) model.handleSkip() }} /></div>
    </form>
  )
}
