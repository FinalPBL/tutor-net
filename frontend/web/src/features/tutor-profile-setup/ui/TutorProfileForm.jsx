import { AvatarUploader, TextAreaField, FormActions } from '@/shared/ui'
import { useTutorProfileForm } from '@/features/tutor-profile-setup/model/useTutorProfileForm.js'
import { BIO_MAX_LENGTH, TEXTAREA_ROWS, PRIMARY_ACTION_LABEL } from '@/features/tutor-profile-setup/model/constants.js'
import { TutorRequiredFields } from '@/features/tutor-profile-setup/ui/TutorRequiredFields.jsx'

export function TutorProfileForm({ onSuccess }) {
  const model = useTutorProfileForm(onSuccess)
  return (
    <form
      noValidate
      onSubmit={model.handleSubmit}
      className="flex w-full flex-col"
    >

      <h2 className="text-3xl font-medium">
        Set up your tutor profile
      </h2>

      <p className="mb-7 mt-2 text-sm text-neutral-500">
        Tell learners a little about how you teach.
      </p>

      <AvatarUploader id="tutorAvatar" file={model.photo} onChange={model.setPhoto} />
      <div className="mb-5">
        <TextAreaField id="bio" label="Bio (optional)" rows={TEXTAREA_ROWS} maxLength={BIO_MAX_LENGTH} value={model.bio} onChange={(event) => model.setBio(event.target.value)} placeholder="Tell learners about your teaching style, strengths, and experience..." />

        <div className="mt-1 flex justify-between text-xs text-neutral-600">
          <span>Keep it short and helpful</span>
          <span>{model.bio.length}/{BIO_MAX_LENGTH}</span>
        </div>
      </div>

      <TutorRequiredFields model={model} />
      <div
        className="mb-6 flex items-start gap-2 text-sm leading-relaxed text-neutral-600"
      >
        <span aria-hidden="true" className="font-bold text-primary">ⓘ</span>
        <p>You can add certificates, work experience, and hourly rates later
        from your profile.</p>
      </div>

      <div>{model.error && <p role="alert" className="mb-4 text-sm text-red-600">{model.error}</p>}
        <FormActions primaryLabel={PRIMARY_ACTION_LABEL} onSkip={model.handleSkip} /></div>
    </form>
  )
}
