import { useState } from 'react'
import { MultiSelectField, ProfileButton } from '@/shared/ui'
import { describeCatalogRef, splitTeachingPairs, toTeachingPairs, useDeclareSkills, useDeclareTeachingPairs, useGrades, useSkillCatalog, useSkillLookup, useSubjects, useTutorCapability } from '@/entities/skill'
import { getSkillErrorMessage } from '@/features/edit-tutor-profile/model/skillErrors'
import { QueryNotice, TutorFields, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// Subjects and grades the tutor teaches (Skill Service teaching pairs). Every selected subject is
// declared for every selected grade; the Skill catalog is the only source of ids.
export function TeachingCapabilitySection({ tutorUserId }) {
  const capability = useTutorCapability(tutorUserId)
  const lookup = useSkillLookup()
  const allSkills = useSkillCatalog({ activeOnly: false })
  const [editing, setEditing] = useState(false)
  const [notice, setNotice] = useState('')
  const { subjectIds, gradeIds } = splitTeachingPairs(capability.data)
  const skillIds = Array.isArray(capability.data?.skillIds) ? capability.data.skillIds : []
  const skillNames = skillIds.map(id => allSkills.data?.find(item => item.id === id)?.name ?? 'Unknown skill').join(', ')
  const names = (ids, catalog, noun) => ids.map(id => describeCatalogRef(catalog, id, noun).label).join(', ')
  return <TutorSection title="Teaching capabilities" action={capability.isSuccess && !editing ? <ProfileButton onClick={() => { setEditing(true); setNotice('') }}>Edit</ProfileButton> : null}>
    {capability.isPending ? <p role="status" className="text-sm text-stone-500">Loading subjects and grades…</p>
      : capability.isError ? <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-red-600">{getSkillErrorMessage(capability.error)}<ProfileButton onClick={() => capability.refetch()}>Try again</ProfileButton></div>
        : editing ? <CapabilityForm tutorUserId={tutorUserId} subjectIds={subjectIds} gradeIds={gradeIds} skillIds={skillIds} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); setNotice('Teaching capabilities saved.') }} />
          : <TutorFields fields={[['Subjects', lookup.subjects ? names(subjectIds, lookup.subjects, 'subject') : ''], ['Grades', lookup.grades ? names(gradeIds, lookup.grades, 'grade') : ''], ['Skills', allSkills.data ? skillNames : '']]} />}
    <QueryNotice notice={notice} />
  </TutorSection>
}

function CapabilityForm({ tutorUserId, subjectIds, gradeIds, skillIds, onClose, onSaved }) {
  const subjects = useSubjects()
  const grades = useGrades()
  const skills = useSkillCatalog()
  const declarePairs = useDeclareTeachingPairs(tutorUserId)
  const declareSkills = useDeclareSkills(tutorUserId)
  const declare = { isPending: declarePairs.isPending || declareSkills.isPending }
  // Only ids still offered by the catalog can be submitted again.
  const [selected, setSelected] = useState({ subjects: subjectIds, grades: gradeIds, skills: skillIds })
  const [error, setError] = useState('')
  const toggle = (key, id) => setSelected(current => ({ ...current, [key]: current[key].includes(id) ? current[key].filter(item => item !== id) : [...current[key], id] }))
  async function submit(event) {
    event.preventDefault()
    if (declare.isPending) return
    const activeSubjects = selected.subjects.filter(id => subjects.data?.some(option => option.id === id))
    const activeGrades = selected.grades.filter(id => grades.data?.some(option => option.id === id))
    if (Boolean(activeSubjects.length) !== Boolean(activeGrades.length)) return setError('Choose at least one subject and one grade, or clear both.')
    setError('')
    const activeSkills = selected.skills.filter(id => skills.data?.some(option => option.id === id))
    const pairs = toTeachingPairs(activeSubjects, activeGrades)
    const samePairs = pairs.length === subjectIds.length * gradeIds.length && activeSubjects.length === subjectIds.length && activeGrades.length === gradeIds.length && activeSubjects.every(id => subjectIds.includes(id)) && activeGrades.every(id => gradeIds.includes(id))
    const sameSkills = activeSkills.length === skillIds.length && activeSkills.every(id => skillIds.includes(id))
    try {
      if (!samePairs) await declarePairs.mutateAsync(pairs)
      if (!sameSkills && skills.isSuccess) await declareSkills.mutateAsync(activeSkills)
      onSaved()
    } catch (failure) { setError(getSkillErrorMessage(failure)) }
  }
  if (subjects.isPending || grades.isPending) return <p role="status" className="text-sm text-stone-500">Loading the subject catalog…</p>
  if (subjects.isError || grades.isError) return <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-red-600">{getSkillErrorMessage(subjects.error ?? grades.error)}<ProfileButton onClick={() => { subjects.refetch(); grades.refetch() }}>Try again</ProfileButton></div>
  return <form noValidate aria-label="Teaching capabilities" aria-busy={declare.isPending} onSubmit={submit}>
    <MultiSelectField id="capability-subjects" label="Subjects you teach" options={subjects.data} values={selected.subjects} onToggle={id => toggle('subjects', id)} disabled={declare.isPending} />
    <MultiSelectField id="capability-grades" label="Grades" options={grades.data} values={selected.grades} onToggle={id => toggle('grades', id)} disabled={declare.isPending} />
    {skills.isSuccess && (skills.data.length
      ? <MultiSelectField id="capability-skills" label="Skills (optional)" options={skills.data} values={selected.skills} onToggle={id => toggle('skills', id)} disabled={declare.isPending} />
      : <p className="mb-5 text-xs text-stone-500">No skills are offered in the catalog yet.</p>)}
    {skills.isError && <p className="mb-5 text-xs text-stone-500">Skills are unavailable right now; subjects and grades can still be saved.</p>}
    {error && <p role="alert" className="mb-3 text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-2 border-t border-stone-200 pt-4">
      <ProfileButton type="submit" variant="solid" disabled={declare.isPending}>{declare.isPending ? 'Saving…' : 'Save capabilities'}</ProfileButton>
      <ProfileButton disabled={declare.isPending} onClick={onClose}>Cancel</ProfileButton>
    </div>
  </form>
}
