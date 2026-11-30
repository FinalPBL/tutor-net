import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { adminApi, getAdminErrorMessage, useAdminMutation, useAdminQuery } from '@/entities/admin'
import { formatLocation, safeImageUrl } from '@/entities/profile'
import { formatApiTeachingMode, formatExperienceDates, formatRate, formatTeachingAreas } from '@/features/edit-tutor-profile'
import { ROUTES } from '@/shared/config'
import { Card, PillButton, SelectField } from '@/shared/ui'
import { AdminPage, ConfirmAction, DataTable, FieldNote, Pager, QueryState, StatusPill, statusTone } from '@/widgets/admin-layout'
import { VERIFICATION_FILTERS, formatDateTime } from '@/pages/admin/model/format'

const SIZE = 20

// Only PENDING records can be decided (Profile `VerificationStatus.decide`).
function DecisionButtons({ status, busy, onDecide, subject }) {
  if (status !== 'PENDING') return null
  return <div className="flex flex-wrap gap-2">
    <PillButton variant="solid" disabled={busy} aria-label={`Approve ${subject}`} onClick={() => onDecide('VERIFIED')}>Approve</PillButton>
    <PillButton disabled={busy} aria-label={`Reject ${subject}`} onClick={() => onDecide('REJECTED')}>Reject</PillButton>
  </div>
}

function useDecision(run, invalidate) {
  const mutation = useAdminMutation(run, invalidate)
  const [confirm, setConfirm] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const ask = next => { setError(''); setNotice(''); setConfirm(next) }
  async function decide() {
    try { await mutation.mutateAsync(confirm); setNotice(`${confirm.subject} ${confirm.status === 'VERIFIED' ? 'approved' : 'rejected'}.`); setConfirm(null) } catch (failure) { setError(getAdminErrorMessage(failure)) }
  }
  const dialog = <ConfirmAction open={Boolean(confirm)} title={confirm ? `${confirm.status === 'VERIFIED' ? 'Approve' : 'Reject'} ${confirm.subject}?` : ''}
    description={confirm?.status === 'VERIFIED' ? 'The record is marked as verified.' : 'The record is marked as rejected; the tutor can update it and request review again.'}
    confirmLabel={confirm?.status === 'VERIFIED' ? 'Approve' : 'Reject'} busy={mutation.isPending} error={error} onCancel={() => setConfirm(null)} onConfirm={decide} />
  return { ask, dialog, notice, busy: mutation.isPending }
}

function CertificateFileButton({ tutorUserId, certificateId, label }) {
  const [state, setState] = useState(null)
  async function load() {
    setState({ loading: true })
    try {
      const link = await adminApi.getCertificateFileLink(tutorUserId, certificateId)
      const url = safeImageUrl(link?.url)
      setState(url ? { url } : { error: 'The file link is not usable.' })
    } catch (failure) { setState({ error: getAdminErrorMessage(failure, 'The file was not opened') }) }
  }
  if (state?.url) return <a href={state.url} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-9 items-center rounded-full border border-primary px-4 text-sm font-semibold text-primary hover:bg-primary/5">Open file</a>
  return <span className="inline-flex flex-col gap-1"><PillButton disabled={state?.loading} aria-label={`View file: ${label}`} onClick={load}>{state?.loading ? 'Opening…' : 'View file'}</PillButton>{state?.error && <span role="alert" className="text-xs text-red-700">{state.error}</span>}</span>
}

// ---- Tutor verification list (GET /admin/profiles) ----
export function AdminTutorsPage() {
  const [status, setStatus] = useState('PENDING')
  const [page, setPage] = useState(0)
  const list = useAdminQuery(['tutors', status, page], signal => adminApi.listTutorProfiles({ status, page, size: SIZE, signal }), { paged: true })
  const items = list.data?.items ?? []
  return <AdminPage title="Tutor verification" description="Tutor profiles by verification status. Open one to review it and decide.">
    <div className="max-w-xs"><SelectField id="admin-tutor-status" label="Status" placeholder="All statuses" options={VERIFICATION_FILTERS.slice(1)} value={status} onChange={event => { setStatus(event.target.value); setPage(0) }} /></div>
    <QueryState query={list} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={list.isSuccess && !items.length ? 'No tutor profiles with this status.' : ''}>
      <DataTable label="Tutor profiles" rowKey={row => row.userId} rows={items} columns={[
        { key: 'name', label: 'Tutor', render: row => <Link to={ROUTES.admin.tutor(row.userId)} className="font-medium text-primary hover:underline">{row.fullName || '(no name yet)'}</Link> },
        { key: 'status', label: 'Verification', render: row => <StatusPill value={row.verificationStatus} tone={statusTone(row.verificationStatus)} /> },
        { key: 'user', label: 'Account', render: row => <Link to={ROUTES.admin.user(row.userId)} className="text-xs text-stone-500 hover:underline">Account</Link> },
        { key: 'open', label: '', render: row => <Link to={ROUTES.admin.tutor(row.userId)} className="text-sm font-semibold text-primary">Review</Link> },
      ]} />
      <Pager page={page} size={SIZE} hasNext={list.data?.hasNext} onPage={setPage} busy={list.isFetching} />
    </QueryState>
  </AdminPage>
}

// ---- One tutor (GET /admin/profiles/{userId}) ----
export function AdminTutorDetailPage() {
  const { userId } = useParams()
  const profile = useAdminQuery(['tutor', userId], signal => adminApi.getAdminProfile(userId, { signal }))
  const tutorDecision = useDecision(({ status }) => adminApi.decideTutor(userId, status), [['tutor', userId], ['tutors']])
  const certificateDecision = useDecision(({ id, status }) => adminApi.decideCertificate(id, status), [['tutor', userId], ['certificates']])
  const data = profile.data
  const tutor = data?.tutor
  return <AdminPage title={data?.fullName || 'Tutor profile'} description="Review the tutor profile, its certificates and decide." actions={<div className="flex gap-2"><Link to={ROUTES.admin.user(userId)}><PillButton>Account</PillButton></Link><Link to={ROUTES.admin.tutors}><PillButton>All tutors</PillButton></Link></div>}>
    <QueryState query={profile} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')}>
      {data && !tutor && <Card><p className="text-sm text-stone-500">This account has no tutor profile yet.</p></Card>}
      {tutor && <>
        <Card>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2"><span className="text-sm text-stone-500">Profile verification</span><StatusPill value={tutor.verificationStatus} tone={statusTone(tutor.verificationStatus)} /><StatusPill value={tutor.visibility === 'PUBLIC' ? 'Public' : 'Hidden'} tone="neutral" /></div>
            <DecisionButtons status={tutor.verificationStatus} busy={tutorDecision.busy} subject="tutor profile" onDecide={status => tutorDecision.ask({ status, subject: `the tutor profile of ${data.fullName || 'this tutor'}` })} />
          </div>
          <FieldNote notice={tutorDecision.notice} />
          <dl className="mt-4 grid gap-4 text-sm sm:grid-cols-2">{[
            ['Full name', data.fullName], ['Location', formatLocation(data.location)], ['Years of experience', tutor.experienceYears ?? ''], ['Teaching mode', formatApiTeachingMode(tutor.teachingMode)],
            ['Teaching areas', formatTeachingAreas(tutor.teachingAreas)], ['Rates', (tutor.rates ?? []).map(formatRate).join(' · ')], ['Missing for public profile', (tutor.missingFields ?? []).join(', ')],
          ].map(([label, value]) => <div key={label}><dt className="text-xs text-stone-500">{label}</dt><dd className="mt-1 break-words">{value === 0 ? 0 : value || '—'}</dd></div>)}</dl>
          {data.bio && <p className="mt-4 whitespace-pre-wrap break-words text-sm text-stone-700">{data.bio}</p>}
        </Card>
        <Card>
          <h2 className="text-base font-semibold text-stone-900">Certificates</h2>
          <FieldNote notice={certificateDecision.notice} />
          {!tutor.certificates?.length ? <p className="mt-2 text-sm text-stone-500">No certificates.</p> : <ul className="mt-2 divide-y divide-stone-100">{tutor.certificates.map(item => <li key={item.id} data-certificate-id={item.id} className="flex flex-wrap items-center justify-between gap-3 py-3 text-sm">
            <div><p className="font-medium text-stone-900">{item.certificateName}</p>{item.issuer && <p className="text-stone-500">{item.issuer}</p>}<div className="mt-1"><StatusPill value={item.verificationStatus} tone={statusTone(item.verificationStatus)} /></div></div>
            <div className="flex flex-wrap gap-2"><CertificateFileButton tutorUserId={userId} certificateId={item.id} label={item.certificateName} /><DecisionButtons status={item.verificationStatus} busy={certificateDecision.busy} subject={`certificate ${item.certificateName}`} onDecide={status => certificateDecision.ask({ id: item.id, status, subject: `certificate “${item.certificateName}”` })} /></div>
          </li>)}</ul>}
        </Card>
        <Card>
          <h2 className="text-base font-semibold text-stone-900">Experience and education</h2>
          <ul className="mt-2 divide-y divide-stone-100 text-sm">
            {(tutor.experiences ?? []).map(item => <li key={item.id} className="py-2"><p className="font-medium">{item.title}</p><p className="text-stone-500">{[item.organization, formatExperienceDates(item)].filter(Boolean).join(' · ')}</p></li>)}
            {(data.educations ?? []).map(item => <li key={item.id} className="py-2"><p className="font-medium">{item.institutionName}</p><p className="text-stone-500">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p></li>)}
            {!tutor.experiences?.length && !data.educations?.length && <li className="py-2 text-stone-500">Nothing added.</li>}
          </ul>
        </Card>
      </>}
    </QueryState>
    {tutorDecision.dialog}
    {certificateDecision.dialog}
  </AdminPage>
}

// ---- Certificates (GET /admin/certificates) ----
export function AdminCertificatesPage() {
  const [status, setStatus] = useState('PENDING')
  const [page, setPage] = useState(0)
  const list = useAdminQuery(['certificates', status, page], signal => adminApi.listCertificates({ status, page, size: SIZE, signal }), { paged: true })
  const decision = useDecision(({ id, status: next }) => adminApi.decideCertificate(id, next), [['certificates']])
  const items = list.data?.items ?? []
  return <AdminPage title="Certificates" description="Tutor certificates by verification status.">
    <div className="max-w-xs"><SelectField id="admin-certificate-status" label="Status" placeholder="All statuses" options={VERIFICATION_FILTERS.slice(1)} value={status} onChange={event => { setStatus(event.target.value); setPage(0) }} /></div>
    <FieldNote notice={decision.notice} />
    <QueryState query={list} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={list.isSuccess && !items.length ? 'No certificates with this status.' : ''}>
      <DataTable label="Certificates" rowKey={row => row.id} rows={items} columns={[
        { key: 'name', label: 'Certificate', render: row => <><p className="font-medium text-stone-900">{row.certificateName}</p>{row.issuer && <p className="text-xs text-stone-500">{row.issuer}</p>}</> },
        { key: 'status', label: 'Status', render: row => <StatusPill value={row.verificationStatus} tone={statusTone(row.verificationStatus)} /> },
        { key: 'decided', label: 'Decided', render: row => (row.verifiedAt ? formatDateTime(row.verifiedAt) : '—') },
        { key: 'tutor', label: 'Tutor', render: row => <Link to={ROUTES.admin.tutor(row.userId)} className="text-sm text-primary hover:underline">Tutor profile</Link> },
        { key: 'actions', label: '', render: row => <div className="flex flex-wrap gap-2"><CertificateFileButton tutorUserId={row.userId} certificateId={row.id} label={row.certificateName} /><DecisionButtons status={row.verificationStatus} busy={decision.busy} subject={`certificate ${row.certificateName}`} onDecide={next => decision.ask({ id: row.id, status: next, subject: `certificate “${row.certificateName}”` })} /></div> },
      ]} />
      <Pager page={page} size={SIZE} hasNext={list.data?.hasNext} onPage={setPage} busy={list.isFetching} />
    </QueryState>
    {decision.dialog}
  </AdminPage>
}
