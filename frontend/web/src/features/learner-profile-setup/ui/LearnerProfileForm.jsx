import { AvatarUploader, TextAreaField, FormActions } from '@/shared/ui'
import { useLearnerProfileForm } from '@/features/learner-profile-setup/model/useLearnerProfileForm.js'
import { GOAL_MAX_LENGTH, TEXTAREA_ROWS, PRIMARY_ACTION_LABEL } from '@/features/learner-profile-setup/model/constants.js'
import { LearnerRequiredFields } from '@/features/learner-profile-setup/ui/LearnerRequiredFields.jsx'

export function LearnerProfileForm({ onSuccess, initialValues, onValuesChange }) {
  const model = useLearnerProfileForm(onSuccess, initialValues, onValuesChange)
  return (
    <form
      noValidate
      onSubmit={model.handleSubmit}
      className="flex w-full flex-col"
    >
      <div className="mb-6">

        <h2 className="text-3xl font-medium tracking-tight">
          Set up your learner profile
        </h2>

        <p className="mt-2 text-sm leading-relaxed text-neutral-600">
          Help TutorNET understand what you want to learn.
        </p>
      </div>

      <AvatarUploader id="learnerAvatar" file={model.photo} onChange={model.setPhoto} />
      <LearnerRequiredFields model={model} />
      <div className="mb-6">
        <TextAreaField id="learningGoal" label="Learning goal (optional)" rows={TEXTAREA_ROWS} maxLength={GOAL_MAX_LENGTH} value={model.learningGoal} onChange={(event) => model.setLearningGoal(event.target.value)} placeholder="For example: improve Grade 9 Math, prepare for an exam, or strengthen English speaking..." />

        <div className="mt-1.5 text-right text-xs text-neutral-500">
          {model.learningGoal.length}/{GOAL_MAX_LENGTH}
        </div>
      </div>

      <div className="mt-4 pb-6">{model.error && <p role="alert" className="mb-4 text-sm text-red-600">{model.error}</p>}
        <FormActions primaryLabel={PRIMARY_ACTION_LABEL} onSkip={model.handleSkip} /></div>
    </form>
  )
}
