import { useState } from 'react'
import { adminApi, getAdminErrorMessage, useAdminMutation, useAdminQuery } from '@/entities/admin'
import { skillKeys } from '@/entities/skill'
import { useQueryClient } from '@tanstack/react-query'
import { Card, ConfirmDialog, Dialog, MultiSelectField, PillButton, SelectField, TextAreaField, TextField } from '@/shared/ui'
import { AdminPage, DataTable, FieldNote, QueryState, StatusPill, statusTone } from '@/widgets/admin-layout'

// Skill Service catalogs (ADMIN writes). Codes are fixed after creation; deactivating keeps
// stored references readable ("no longer offered"). Field limits are the Skill DTO ones.
const CONFIG = {
  subjects: {
    title: 'Subjects', noun: 'subject', description: 'Subjects offered in requests and tutor capabilities.',
    fields: [{ key: 'code', label: 'Code', create: true, min: 2, max: 64 }, { key: 'name', label: 'Name', min: 2, max: 150 }, { key: 'description', label: 'Description', textarea: true }],
  },
  grades: {
    title: 'Grades', noun: 'grade', description: 'Grades in display order.',
    fields: [{ key: 'code', label: 'Code', create: true, min: 2, max: 64 }, { key: 'name', label: 'Name', min: 1, max: 100 }, { key: 'sortOrder', label: 'Sort order', number: true }],
  },
  skills: {
    title: 'Skills', noun: 'skill', description: 'Named skills tutors can declare, optionally linked to subjects.',
    fields: [{ key: 'name', label: 'Name', min: 1, max: 150 }, { key: 'description', label: 'Description', textarea: true }, { key: 'subjectIds', label: 'Linked subjects', subjects: true }],
  },
}

function validate(fields, values, creating) {
  for (const field of fields) {
    if (field.create && !creating) continue
    const value = values[field.key]
    if (field.min && (!String(value ?? '').trim() || String(value).trim().length < field.min || String(value).trim().length > field.max)) return `${field.label}: use ${field.min}–${field.max} characters.`
    if (field.number && value !== '' && value != null && !Number.isInteger(Number(value))) return `${field.label}: use a whole number.`
  }
  return ''
}
function toBody(fields, values, creating, initial) {
  const body = {}
  for (const field of fields) {
    if (field.create && !creating) continue
    let value = values[field.key]
    if (field.number) value = value === '' || value == null ? null : Number(value)
    else if (!field.subjects) value = String(value ?? '').trim() || null
    // Partial update: unchanged values are not sent (the Skill Service keeps them).
    if (!creating && JSON.stringify(value) === JSON.stringify(initial[field.key] ?? (field.subjects ? [] : null))) continue
    if (creating && value == null) continue
    body[field.key] = value
  }
  return body
}

export function AdminCatalogPage({ kind }) {
  const config = CONFIG[kind]
  const client = useQueryClient()
  const list = useAdminQuery(['catalog', kind], signal => adminApi.listCatalog(kind, { signal }))
  const subjects = useAdminQuery(['catalog', 'subjects'], signal => adminApi.listCatalog('subjects', { signal }), { enabled: kind === 'skills' })
  // Learner/tutor forms read the public catalog cache; refresh it after an admin change.
  const refreshPublic = () => client.invalidateQueries({ queryKey: skillKeys.all })
  const save = useAdminMutation(({ itemId, body }) => (itemId ? adminApi.updateCatalogItem(kind, itemId, body) : adminApi.createCatalogItem(kind, body)), [['catalog', kind]])
  const toggle = useAdminMutation(({ itemId, active }) => adminApi.updateCatalogItem(kind, itemId, { active }), [['catalog', kind]])
  const [editing, setEditing] = useState(null)
  const [confirm, setConfirm] = useState(null)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [relations, setRelations] = useState(null)
  const items = [...(list.data ?? [])].sort((a, b) => (kind === 'grades' ? (a.sortOrder ?? 0) - (b.sortOrder ?? 0) : String(a.name).localeCompare(String(b.name))))
  const subjectName = subjectId => subjects.data?.find(item => item.id === subjectId)?.name ?? 'Unknown subject'
  async function setActive() {
    const target = confirm
    setConfirm(null); setError(''); setNotice('')
    try { await toggle.mutateAsync({ itemId: target.id, active: target.active }); refreshPublic(); setNotice(`${target.name} ${target.active ? 'activated' : 'deactivated'}.`) } catch (failure) { setError(getAdminErrorMessage(failure)) }
  }
  const columns = [
    ...(kind !== 'skills' ? [{ key: 'code', label: 'Code', render: row => <span className="font-mono text-xs">{row.code}</span> }] : []),
    { key: 'name', label: 'Name', render: row => <><p className="font-medium text-stone-900">{row.name}</p>{row.description && <p className="text-xs text-stone-500">{row.description}</p>}</> },
    ...(kind === 'grades' ? [{ key: 'order', label: 'Order', render: row => row.sortOrder }] : []),
    ...(kind === 'skills' ? [{ key: 'subjects', label: 'Subjects', render: row => (row.subjectIds ?? []).map(subjectName).join(', ') || '—' }] : []),
    { key: 'status', label: 'Status', render: row => <StatusPill value={row.status} tone={statusTone(row.status)} /> },
    { key: 'actions', label: '', render: row => <div className="flex flex-wrap gap-2">
      <PillButton aria-label={`Edit ${row.name}`} onClick={() => { setNotice(''); setError(''); setEditing(row) }}>Edit</PillButton>
      {row.status === 'ACTIVE'
        ? <PillButton aria-label={`Deactivate ${row.name}`} disabled={toggle.isPending} onClick={() => setConfirm({ id: row.id, name: row.name, active: false })}>Deactivate</PillButton>
        : <PillButton aria-label={`Activate ${row.name}`} disabled={toggle.isPending} onClick={() => setConfirm({ id: row.id, name: row.name, active: true })}>Activate</PillButton>}
      {kind === 'skills' && <PillButton aria-label={`Relationships of ${row.name}`} onClick={() => setRelations(row)}>Relationships</PillButton>}
    </div> },
  ]
  return <AdminPage title={config.title} description={config.description} actions={<PillButton variant="solid" onClick={() => { setNotice(''); setError(''); setEditing('new') }}>Add {config.noun}</PillButton>}>
    <FieldNote notice={notice} error={error} />
    <QueryState query={list} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={list.isSuccess && !items.length ? `No ${config.noun}s yet.` : ''}>
      <DataTable label={config.title} rowKey={row => row.id} rows={items} columns={columns} />
    </QueryState>
    {editing && <CatalogForm config={config} item={editing === 'new' ? null : editing} subjects={subjects.data ?? []} mutation={save}
      onClose={() => setEditing(null)} onSaved={text => { setEditing(null); refreshPublic(); setNotice(text) }} />}
    <ConfirmDialog open={Boolean(confirm)} title={confirm ? `${confirm.active ? 'Activate' : 'Deactivate'} ${confirm.name}?${confirm.active ? '' : ' It will no longer be offered in forms; existing references keep their name.'}` : ''} confirmLabel={confirm?.active ? 'Activate' : 'Deactivate'} cancelLabel="Cancel" onCancel={() => setConfirm(null)} onConfirm={setActive} />
    {relations && <SkillRelationships skill={relations} skills={items} onClose={() => setRelations(null)} />}
  </AdminPage>
}

function CatalogForm({ config, item, subjects, mutation, onClose, onSaved }) {
  const creating = !item
  const initial = Object.fromEntries(config.fields.map(field => [field.key, field.subjects ? item?.subjectIds ?? [] : field.number ? item?.sortOrder ?? '' : item?.[field.key] ?? '']))
  const [values, setValues] = useState(initial)
  const [error, setError] = useState('')
  const set = (key, value) => setValues(current => ({ ...current, [key]: value }))
  async function submit(event) {
    event.preventDefault()
    if (mutation.isPending) return
    const problem = validate(config.fields, values, creating)
    if (problem) return setError(problem)
    const body = toBody(config.fields, values, creating, initial)
    if (!creating && !Object.keys(body).length) return onClose()
    setError('')
    try { await mutation.mutateAsync({ itemId: item?.id, body }); onSaved(`${config.noun[0].toUpperCase()}${config.noun.slice(1)} ${creating ? 'created' : 'updated'}.`) } catch (failure) { setError(getAdminErrorMessage(failure, 'Nothing was saved')) }
  }
  const activeSubjects = subjects.filter(subject => subject.status === 'ACTIVE' || values.subjectIds?.includes(subject.id)).map(subject => ({ id: subject.id, name: subject.status === 'ACTIVE' ? subject.name : `${subject.name} (inactive)` }))
  return <Dialog open title={creating ? `Add ${config.noun}` : `Edit ${item.name}`} onClose={mutation.isPending ? () => {} : onClose} size="sm">
    <form noValidate onSubmit={submit} aria-busy={mutation.isPending} className="mt-3 space-y-4">
      <fieldset disabled={mutation.isPending} className="space-y-4">
        {config.fields.map(field => {
          if (field.create && !creating) return <p key={field.key} className="text-sm text-stone-600">{field.label}: <span className="font-mono">{item[field.key]}</span> (cannot be changed)</p>
          if (field.subjects) return <MultiSelectField key={field.key} id={`catalog-${field.key}`} label={field.label} options={activeSubjects} values={values.subjectIds ?? []} onToggle={value => set('subjectIds', values.subjectIds.includes(value) ? values.subjectIds.filter(entry => entry !== value) : [...values.subjectIds, value])} />
          if (field.textarea) return <TextAreaField key={field.key} id={`catalog-${field.key}`} label={`${field.label} (optional)`} rows={3} value={values[field.key] ?? ''} onChange={event => set(field.key, event.target.value)} />
          return <TextField key={field.key} id={`catalog-${field.key}`} label={field.number ? `${field.label} (optional)` : field.label} required={!field.number} type={field.number ? 'number' : 'text'} maxLength={field.max} value={values[field.key] ?? ''} onChange={event => set(field.key, event.target.value)} hint={field.key === 'code' ? 'The Skill Service stores it in upper case, e.g. MATH or GRADE_10. It cannot be changed later.' : undefined} />
        })}
      </fieldset>
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
      <div className="flex justify-end gap-2"><PillButton disabled={mutation.isPending} onClick={onClose}>Cancel</PillButton><PillButton type="submit" variant="solid" disabled={mutation.isPending}>{mutation.isPending ? 'Saving…' : creating ? `Add ${config.noun}` : 'Save changes'}</PillButton></div>
    </form>
  </Dialog>
}

const RELATIONSHIP_TYPES = [{ id: 'PREREQUISITE', name: 'Prerequisite' }, { id: 'SUBSKILL', name: 'Sub-skill' }, { id: 'RELATED', name: 'Related' }]
function SkillRelationships({ skill, skills, onClose }) {
  const list = useAdminQuery(['skill', skill.id, 'relationships'], signal => adminApi.listSkillRelationships(skill.id, { signal }))
  const create = useAdminMutation(body => adminApi.createSkillRelationship(body), [['skill', skill.id, 'relationships']])
  const [target, setTarget] = useState('')
  const [type, setType] = useState('RELATED')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const name = skillId => skills.find(item => item.id === skillId)?.name ?? 'Unknown skill'
  async function add(event) {
    event.preventDefault()
    if (!target) return setError('Choose a skill.')
    setError(''); setNotice('')
    try { await create.mutateAsync({ sourceSkillId: skill.id, targetSkillId: target, relationshipType: type }); setTarget(''); setNotice('Relationship added.') } catch (failure) { setError(getAdminErrorMessage(failure, 'Nothing was added')) }
  }
  return <Dialog open title={`Relationships of ${skill.name}`} onClose={onClose} size="sm">
    <div className="mt-3 space-y-4">
      <QueryState query={list} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={list.isSuccess && !list.data.length ? 'No relationships yet.' : ''}>
        <Card padding="compact"><ul className="space-y-1 text-sm">{(list.data ?? []).map(item => <li key={item.id}>{name(item.sourceSkillId)} → <span className="font-medium">{RELATIONSHIP_TYPES.find(entry => entry.id === item.relationshipType)?.name ?? item.relationshipType}</span> → {name(item.targetSkillId)}</li>)}</ul></Card>
      </QueryState>
      <form onSubmit={add} className="space-y-3" aria-busy={create.isPending}>
        <SelectField id="relationship-type" label="Type" placeholder="Choose a type" options={RELATIONSHIP_TYPES} value={type} onChange={event => setType(event.target.value)} />
        <SelectField id="relationship-target" label="Related skill" placeholder="Choose a skill" options={skills.filter(item => item.id !== skill.id).map(item => ({ id: item.id, name: item.name }))} value={target} onChange={event => setTarget(event.target.value)} />
        <FieldNote notice={notice} error={error} />
        <div className="flex justify-end gap-2"><PillButton onClick={onClose}>Close</PillButton><PillButton type="submit" variant="solid" disabled={create.isPending}>{create.isPending ? 'Adding…' : 'Add relationship'}</PillButton></div>
      </form>
    </div>
  </Dialog>
}
