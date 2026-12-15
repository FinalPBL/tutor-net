import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { listGrades, listSkills, listSubjects } from '@/entities/skill/api/catalogApi'
import { tokenStore } from '@/shared/api'
import { PillButton } from '@/shared/ui'
import { getTutorCapability, saveTutorSkills, saveTutorTeachingPairs } from '../api/tutorCapabilityApi'

const optionName = (items, id) => items.find(item => item.id === id)?.name ?? 'Unavailable catalog item'
const pairKey = ({ subjectId, gradeId }) => `${subjectId}/${gradeId}`

function CatalogSelect({ label, items, value, onChange }) {
  return <label className="grid gap-1 text-sm">{label}
    <select className="rounded border border-stone-300 p-2" value={value} onChange={event => onChange(event.target.value)}>
      <option value="">Choose {label.toLowerCase()}</option>
      {items.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}
    </select>
  </label>
}

export function TutorCapabilityEditor({ userId }) {
  const epoch = tokenStore.epoch
  const queryClient = useQueryClient()
  const capabilityKey = ['tutor-capability', userId, epoch]
  const capability = useQuery({
    queryKey: capabilityKey,
    queryFn: ({ signal }) => getTutorCapability(userId, signal),
    retry: false,
  })
  const catalog = useQuery({
    queryKey: ['tutor-capability-catalog', userId, epoch],
    queryFn: ({ signal }) => Promise.all([listSubjects, listGrades, listSkills].map(list => list(undefined, { signal }))),
    retry: false,
  })
  const [subjectId, setSubject] = useState('')
  const [gradeId, setGrade] = useState('')
  const [skillId, setSkill] = useState('')
  const [pairsDraft, setPairs] = useState(null)
  const [skillsDraft, setSkills] = useState(null)
  const savePairs = useMutation({
    mutationFn: pairs => saveTutorTeachingPairs(userId, pairs),
    onSuccess: data => {
      queryClient.setQueryData(capabilityKey, data)
      setPairs(null)
    },
  })
  const saveSkills = useMutation({
    mutationFn: ids => saveTutorSkills(userId, ids),
    onSuccess: data => {
      queryClient.setQueryData(capabilityKey, data)
      setSkills(null)
    },
  })

  if (capability.isError || catalog.isError) return <p role="alert">Teaching capabilities are unavailable.</p>
  if (!capability.data || !catalog.data) return <p role="status">Loading teaching capabilities…</p>

  const [subjects, grades, skills] = catalog.data
  const pairs = pairsDraft ?? capability.data.teachingPairs
  const skillIds = skillsDraft ?? capability.data.skillIds
  const busy = savePairs.isPending || saveSkills.isPending
  const newPair = { subjectId, gradeId }
  const canAddPair = subjectId && gradeId && !pairs.some(pair => pairKey(pair) === pairKey(newPair))
  return <div className="space-y-4">
    <fieldset disabled={busy} className="space-y-2">
      <legend className="font-medium">Teaching pairs</legend>
      <ul className="space-y-1 text-sm">
        {pairs.map(pair => <li key={pairKey(pair)}>
          {optionName(subjects, pair.subjectId)} · {optionName(grades, pair.gradeId)}{' '}
          <button type="button" className="underline" onClick={() => setPairs(pairs.filter(item => pairKey(item) !== pairKey(pair)))}>Remove</button>
        </li>)}
      </ul>
      <div className="flex flex-wrap items-end gap-2">
        <CatalogSelect label="Subject" items={subjects} value={subjectId} onChange={setSubject} />
        <CatalogSelect label="Grade" items={grades} value={gradeId} onChange={setGrade} />
        <PillButton disabled={!canAddPair} onClick={() => setPairs([...pairs, newPair])}>Add pair</PillButton>
      </div>
      <PillButton disabled={pairsDraft === null} onClick={() => savePairs.mutate(pairs)}>Save teaching pairs</PillButton>
      <SaveStatus mutation={savePairs} />
    </fieldset>
    <fieldset disabled={busy} className="space-y-2">
      <legend className="font-medium">Skills</legend>
      <ul className="space-y-1 text-sm">
        {skillIds.map(id => <li key={id}>{optionName(skills, id)}{' '}
          <button type="button" className="underline" onClick={() => setSkills(skillIds.filter(item => item !== id))}>Remove</button>
        </li>)}
      </ul>
      <div className="flex flex-wrap items-end gap-2">
        <CatalogSelect label="Skill" items={skills} value={skillId} onChange={setSkill} />
        <PillButton disabled={!skillId || skillIds.includes(skillId)} onClick={() => setSkills([...skillIds, skillId])}>Add skill</PillButton>
      </div>
      <PillButton disabled={skillsDraft === null} onClick={() => saveSkills.mutate(skillIds)}>Save skills</PillButton>
      <SaveStatus mutation={saveSkills} />
    </fieldset>
  </div>
}

function SaveStatus({ mutation }) {
  if (mutation.isError) {
    const code = mutation.error?.response?.data?.code
    return <p role="alert">{code === 'FORBIDDEN' ? 'You cannot change these teaching capabilities.' : 'Changes could not be saved.'}</p>
  }
  if (mutation.isPending) return <p role="status">Saving…</p>
  return mutation.isSuccess ? <p role="status">Saved.</p> : null
}
