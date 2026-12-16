// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React, { useEffect, useState, useSyncExternalStore } from 'react'
import { Link } from 'react-router-dom'
import { requestAssistantRecommendations } from '@/entities/assistant'
import { useInboxActorId } from '@/entities/user'
import { getSessionUserId } from '@/entities/profile'
import { tokenStore } from '@/shared/api'
import { getHttpStatus } from '@/shared/api/authErrors'
import { ROUTES } from '@/shared/config'

const EMPTY_FORM = { mode: 'QUESTION', selectedOpportunityId: '', question: '', subjectId: '', gradeId: '', deliveryMode: 'BOTH' }

function resultMessage(result) {
  if (result?.outcome === 'MATCHES') return 'Recommendations ready'
  if (result?.outcome === 'NO_MATCHES') return 'No matching tutors were found'
  if (result?.outcome === 'CLARIFICATION_REQUIRED') return result.clarificationMessage || 'More information is needed to find a tutor.'
  if (result?.outcome === 'UNAVAILABLE') return result.unavailableReasons?.join(', ') || 'Assistant is temporarily unavailable.'
  return 'Assistant returned an unknown result.'
}

export function AssistantPage() {
  const [form, setForm] = useState(EMPTY_FORM)
  const [status, setStatus] = useState('idle')
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const actorId = useInboxActorId()
  const sessionEpoch = useSyncExternalStore(tokenStore.subscribe, () => tokenStore.epoch, () => 0)

  useEffect(() => {
    setForm(EMPTY_FORM)
    setStatus('idle')
    setResult(null)
    setError(null)
  }, [actorId, sessionEpoch])

  function update(field, value) {
    setForm(current => ({ ...current, [field]: value }))
  }

  async function submit(event) {
    event.preventDefault()
    setStatus('loading')
    setError(null)
    setResult(null)
    const requestEpoch = tokenStore.epoch
    const requestActorId = actorId
    const request = form.mode === 'QUESTION'
      ? { mode: 'QUESTION', selectedOpportunityId: form.selectedOpportunityId.trim(), question: form.question.trim() }
      : { mode: 'CRITERIA', criteria: { subjectId: form.subjectId.trim(), gradeId: form.gradeId.trim(), deliveryMode: form.deliveryMode } }
    try {
      const next = await requestAssistantRecommendations(request, undefined, { expectedSessionEpoch: requestEpoch })
      const currentActorId = getSessionUserId()
      if (tokenStore.epoch !== requestEpoch || (requestActorId && currentActorId && currentActorId !== requestActorId)) return
      setResult(next)
      setStatus('ready')
    } catch (cause) {
      const currentActorId = getSessionUserId()
      if (tokenStore.epoch !== requestEpoch || (requestActorId && currentActorId && currentActorId !== requestActorId)) return
      setError(cause)
      setStatus('error')
    }
  }

  const statusCode = getHttpStatus(error)
  const authRequired = statusCode === 401
  const unavailable = statusCode === 503 || !error?.response

  return <main className="mx-auto min-h-screen max-w-3xl px-5 py-10">
    <Link to={ROUTES.home} className="mb-6 inline-block text-sm text-primary underline">Back to Dashboard</Link>
    <h1 className="text-3xl font-medium">Tutor Assistant</h1>
    <p className="mt-3 text-sm text-neutral-600">Ask the authenticated TutorNET Assistant for eligible tutor recommendations.</p>
    <form className="mt-6 space-y-4 rounded-xl border border-stone-200 bg-white p-5" onSubmit={submit}>
      <label className="block text-sm font-medium" htmlFor="assistant-mode">Request mode</label>
      <select id="assistant-mode" value={form.mode} onChange={event => update('mode', event.target.value)} className="w-full rounded border p-2">
        <option value="QUESTION">Question</option>
        <option value="CRITERIA">Criteria</option>
      </select>
      {form.mode === 'QUESTION' ? <>
        <label className="block text-sm font-medium" htmlFor="assistant-opportunity">Selected opportunity ID</label>
        <input id="assistant-opportunity" required value={form.selectedOpportunityId} onChange={event => update('selectedOpportunityId', event.target.value)} className="w-full rounded border p-2" />
        <label className="block text-sm font-medium" htmlFor="assistant-question">Question</label>
        <textarea id="assistant-question" required value={form.question} onChange={event => update('question', event.target.value)} className="w-full rounded border p-2" rows="3" />
      </> : <>
        <label className="block text-sm font-medium" htmlFor="assistant-subject">Subject ID</label>
        <input id="assistant-subject" required value={form.subjectId} onChange={event => update('subjectId', event.target.value)} className="w-full rounded border p-2" />
        <label className="block text-sm font-medium" htmlFor="assistant-grade">Grade ID</label>
        <input id="assistant-grade" required value={form.gradeId} onChange={event => update('gradeId', event.target.value)} className="w-full rounded border p-2" />
        <label className="block text-sm font-medium" htmlFor="assistant-delivery">Delivery mode</label>
        <select id="assistant-delivery" value={form.deliveryMode} onChange={event => update('deliveryMode', event.target.value)} className="w-full rounded border p-2"><option>ONLINE</option><option>OFFLINE</option><option>BOTH</option></select>
      </>}
      <button type="submit" disabled={status === 'loading'} className="rounded-full bg-primary px-5 py-2 font-semibold text-white disabled:opacity-60">{status === 'loading' ? 'Finding tutors…' : 'Get tutor recommendations'}</button>
    </form>
    {status === 'loading' && <p role="status" className="mt-5 text-sm text-neutral-600">Finding tutors…</p>}
    {authRequired && <div role="alert" className="mt-5 rounded border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900"><p>Your Assistant session is unavailable.</p><Link className="mt-2 inline-block font-semibold underline" to={ROUTES.login}>Sign in again</Link></div>}
    {error && !authRequired && <div role="alert" className="mt-5 rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700"><p>{unavailable ? 'Assistant is temporarily unavailable.' : 'Assistant could not process this request.'}</p><button type="button" className="mt-2 font-semibold underline" onClick={() => { void submit({ preventDefault() {} }) }}>Try again</button></div>}
    {result && <section aria-live="polite" className="mt-5 rounded-xl border border-stone-200 bg-white p-5"><h2 className="font-semibold">{resultMessage(result)}</h2>{result.outcome === 'MATCHES' && <ul className="mt-3 list-disc pl-5">{(result.items ?? []).map((item, index) => <li key={item.tutorUserId ?? item.tutorId ?? index}>{item.tutorUserId ?? item.tutorId ?? JSON.stringify(item)}</li>)}</ul>}{result.outcome === 'CLARIFICATION_REQUIRED' && result.clarificationCodes?.length > 0 && <p className="mt-2 text-sm text-neutral-600">Codes: {result.clarificationCodes.join(', ')}</p>}</section>}
  </main>
}
