import { useState } from 'react'
import { MultiSelectField, PillButton } from '@/shared/ui'
import { describeCatalogRef, splitTeachingPairs, toTeachingPairs, useDeclareTeachingPairs, useGrades, useSkillLookup, useSubjects, useTutorCapability } from '@/entities/skill'
import { getSkillErrorMessage } from '@/features/edit-tutor-profile/model/skillErrors'
import { QueryNotice, TutorFields, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// Subjects and grades the tutor teaches (Skill Service teaching pairs). Every selected subject is
// declared for every selected grade; the Skill catalog is the only source of ids.
export function TeachingCapabilitySection({ tutorUserId }) {
  const capability = useTutorCapability(tutorUserId)
  const lookup = useSkillLookup()
  const [editing, setEditing] = useState(false)
  const [notice, setNotice] = useState('')
  const { subjectIds, gradeIds } = splitTeachingPairs(capability.data)
  const names = (ids, catalog, noun) => ids.map(id => describeCatalogRef(catalog, id, noun).label).join(', ')
  return <TutorSection title="Teaching capabilities" action={capability.isSuccess && !editing ? <PillButton onClick={() => { setEditing(true); setNotice('') }}>Edit</PillButton> : null}>
    {capability.isPending ? <p role="status" className="text-sm text-stone-500">Loading subjects and grades…</p>
      : capability.isError ? <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-red-600">{getSkillErrorMessage(capability.error)}<PillButton onClick={() => capability.refetch()}>Try again</PillButton></div>
        : editing ? <CapabilityForm tutorUserId={tutorUserId} subjectIds={subjectIds} gradeIds={gradeIds} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setNotice('Subjects and grades saved.') }} />
          : <TutorFields fields={[['Subjects', lookup.subjects ? names(subjectIds, lookup.subjects, 'subject') : ''], ['Grades', lookup.grades ? names(gradeIds, lookup.grades, 'grade') : '']]} />}
    <QueryNotice notice={notice} />
  </TutorSection>
}

function CapabilityForm({ tutorUserId, subjectIds, gradeIds, onClose, onSaved }) {
  const subjects = useSubjects()
  const grades = useGrades()
  const declare = useDeclareTeachingPairs(tutorUserId)
  // Only ids still offered by the catalog can be submitted again.
  const [selected, setSelected] = useState({ subjects: subjectIds, grades: gradeIds })
  const [error, setError] = useState('')
  const toggle = (key, id) => setSelected(current => ({ ...current, [key]: current[key].includes(id) ? current[key].filter(item => item !== id) : [...current[key], id] }))
  async function submit(event) {
    event.preventDefault()
    if (declare.isPending) return
    const activeSubjects = selected.subjects.filter(id => subjects.data?.some(option => option.id === id))
    const activeGrades = selected.grades.filter(id => grades.data?.some(option => option.id === id))
    if (Boolean(activeSubjects.length) !== Boolean(activeGrades.length)) return setError('Choose at least one subject and one grade, or clear both.')
    setError('')
    try { await declare.mutateAsync(toTeachingPairs(activeSubjects, activeGrades)); onSaved() } catch (failure) { setError(getSkillErrorMessage(failure)) }
  }
  if (subjects.isPending || grades.isPending) return <p role="status" className="text-sm text-stone-500">Loading the subject catalog…</p>
  if (subjects.isError || grades.isError) return <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-red-600">{getSkillErrorMessage(subjects.error ?? grades.error)}<PillButton onClick={() => { subjects.refetch(); grades.refetch() }}>Try again</PillButton></div>
  return <form noValidate aria-label="Teaching capabilities" aria-busy={declare.isPending} onSubmit={submit}>
    <MultiSelectField id="capability-subjects" label="Subjects you teach" options={subjects.data} values={selected.subjects} onToggle={id => toggle('subjects', id)} disabled={declare.isPending} />
    <MultiSelectField id="capability-grades" label="Grades" options={grades.data} values={selected.grades} onToggle={id => toggle('grades', id)} disabled={declare.isPending} />
    {error && <p role="alert" className="mb-3 text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-2 border-t border-stone-200 pt-4">
      <PillButton type="submit" variant="solid" disabled={declare.isPending}>{declare.isPending ? 'Saving…' : 'Save subjects and grades'}</PillButton>
      <PillButton disabled={declare.isPending} onClick={onClose}>Cancel</PillButton>
    </div>
  </form>
}
