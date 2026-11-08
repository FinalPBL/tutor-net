import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { LearnerProfileForm } from '@/features/learner-profile-setup'
import { completeMockLearnerProfile } from '@/entities/onboarding'
import { ConfirmDialog } from '@/shared/ui'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'

export function LearnerProfileEditor({ initialValues, next }) {
  const [baseline] = useState(() => initialValues ?? { grade: '', location: '', interestedSubjects: [], learningGoal: '' })
  const [values, setValues] = useState(baseline)
  const allowNavigation = useRef(false)
  const navigate = useNavigate()
  const comparable = value => JSON.stringify({ grade: value.grade, location: value.location, interestedSubjects: value.interestedSubjects, learningGoal: value.learningGoal })
  const dirty = comparable(values) !== comparable(baseline) || Boolean(values.photo)
  const blocker = useUnsavedNavigation(dirty, allowNavigation)
  return <>
    <LearnerProfileForm initialValues={baseline} onValuesChange={setValues} onSuccess={submitted => {
      if (completeMockLearnerProfile(submitted)) { allowNavigation.current = true; navigate(next, { replace: true }) }
    }} />
    <ConfirmDialog open={blocker.state === 'blocked'} title="Discard unsaved learner profile changes?" confirmLabel="Discard" cancelLabel="Keep editing" onConfirm={() => blocker.proceed?.()} onCancel={() => blocker.reset?.()} />
  </>
}
