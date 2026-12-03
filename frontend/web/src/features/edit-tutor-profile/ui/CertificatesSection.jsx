import { ProfileItem, ProfileAddButton, ProfileIconButton, ProfileVerificationBadge, FileIcon } from '@/shared/ui'
import { useState } from 'react'
import { ConfirmDialog, ProfileButton, TextField } from '@/shared/ui'
import { getTutorProfileErrorMessage, profileApi, safeImageUrl, useTutorProfileMutation } from '@/entities/profile'
import { CERTIFICATE_ACCEPT, CERTIFICATE_STATUS_LABELS, certificateFileError, validateCertificate } from '@/features/edit-tutor-profile/model/tutorProfile'
import { QueryNotice, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// Certificates (multipart upload: metadata + PDF/JPG/PNG ≤ 10 MB). Each one is reviewed by an
// administrator; its status comes from the Profile Service. Files are opened through a
// short-lived signed link requested on demand.
export function CertificatesSection({ tutor }) {
  const create = useTutorProfileMutation('createCertificate')
  const update = useTutorProfileMutation('updateCertificate')
  const replace = useTutorProfileMutation('replaceCertificateFile')
  const remove = useTutorProfileMutation('deleteCertificate')
  const resubmit = useTutorProfileMutation('requestCertificateVerification')
  const [editing, setEditing] = useState(null)
  const [pendingDelete, setPendingDelete] = useState(null)
  const [links, setLinks] = useState({})
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const items = tutor?.certificates ?? []
  const busy = create.isPending || update.isPending || replace.isPending || remove.isPending || resubmit.isPending
  const open = id => { setEditing(id); setNotice(''); setError('') }

  async function getLink(item) {
    setError('')
    setLinks(current => ({ ...current, [item.id]: { loading: true } }))
    try {
      const link = await profileApi.getCertificateLink(item.fileUrl)
      const url = safeImageUrl(link?.url)
      if (!url) throw new Error('Unexpected link')
      setLinks(current => ({ ...current, [item.id]: { url } }))
    } catch (failure) {
      setLinks(current => ({ ...current, [item.id]: null }))
      setError(failure?.response ? getTutorProfileErrorMessage(failure) : 'The certificate file could not be opened. Please try again.')
    }
  }
  async function requestReview(item) {
    setNotice(''); setError('')
    try { await resubmit.mutateAsync(item.id); setNotice(`${item.certificateName} was sent for review again.`) } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }
  async function confirmDelete() {
    const target = pendingDelete
    setPendingDelete(null); setNotice(''); setError('')
    try { await remove.mutateAsync(target.id); setNotice('Certificate removed.') } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }

  return <TutorSection title="Certificates" action={tutor && !editing ? <ProfileAddButton disabled={busy} onClick={() => open('new')}>Add certificate</ProfileAddButton> : null}>
    {!tutor ? <p className="text-sm text-stone-500">Create your tutor profile first.</p> : <>
      {!items.length && editing !== 'new' && <p className="text-sm text-stone-500">No certificates added yet.</p>}
      {items.length > 0 && <ul className="divide-y divide-stone-200">{items.map(item => editing === item.id
        ? <li key={item.id} className="py-3"><CertificateForm certificate={item} update={update} replace={replace} onClose={() => setEditing(null)} onSaved={text => { setEditing(null); setLinks(current => ({ ...current, [item.id]: null })); setNotice(text) }} /></li>
        : <ProfileItem key={item.id} data-certificate-id={item.id}>
          <div className="min-w-0 text-sm">
            <p className="break-words font-medium text-stone-900">{item.certificateName}</p>
            {item.issuer && <p className="mt-1 break-words text-stone-600">{item.issuer}</p>}
            <div className="mt-2"><ProfileVerificationBadge status={item.verificationStatus}>{CERTIFICATE_STATUS_LABELS[item.verificationStatus] ?? 'Status unavailable'}</ProfileVerificationBadge></div>
          </div>
          {!editing && <div className="flex shrink-0 flex-wrap gap-2">
            {links[item.id]?.url
              ? <a href={links[item.id].url} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center rounded-lg border border-stone-300 px-3 py-2 text-sm font-semibold text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><FileIcon className="mr-2 h-4 w-4" />Open file</a>
              : <ProfileButton disabled={busy || links[item.id]?.loading} aria-label={`View file: ${item.certificateName}`} onClick={() => getLink(item)}><FileIcon className="h-4 w-4" />{links[item.id]?.loading ? 'Opening…' : 'View file'}</ProfileButton>}
            {item.verificationStatus === 'REJECTED' && <ProfileButton disabled={busy} aria-label={`Request review again: ${item.certificateName}`} onClick={() => requestReview(item)}>Request review again</ProfileButton>}
            <ProfileIconButton disabled={busy} aria-label={`Edit certificate: ${item.certificateName}`} onClick={() => open(item.id)}>Edit</ProfileIconButton>
            <ProfileIconButton disabled={busy} aria-label={`Delete certificate: ${item.certificateName}`} onClick={() => setPendingDelete(item)}>Delete</ProfileIconButton>
          </div>}
        </ProfileItem>)}</ul>}
      {editing === 'new' && <CertificateForm create={create} onClose={() => setEditing(null)} onSaved={text => { setEditing(null); setNotice(text) }} />}
    </>}
    <QueryNotice notice={notice} error={error} />
    <ConfirmDialog buttonComponent={ProfileButton} open={Boolean(pendingDelete)} title={`Delete ${pendingDelete?.certificateName ?? 'this certificate'}?`} confirmLabel="Delete" cancelLabel="Keep" onCancel={() => setPendingDelete(null)} onConfirm={confirmDelete} />
  </TutorSection>
}

// New certificate: name, issuer and file. Existing: name/issuer (merge patch) and, optionally, a new file.
function CertificateForm({ certificate, create, update, replace, onClose, onSaved }) {
  const [values, setValues] = useState({ certificateName: certificate?.certificateName ?? '', issuer: certificate?.issuer ?? '' })
  const [file, setFile] = useState(null)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function submit(event) {
    event.preventDefault()
    if (busy) return
    const found = validateCertificate(values)
    const fileProblem = certificate && !file ? '' : certificateFileError(file)
    if (fileProblem) found.file = fileProblem
    setErrors(found); setError('')
    if (Object.keys(found).length) return setError('Please fix the highlighted fields.')
    const certificateName = values.certificateName.trim()
    const issuer = values.issuer.trim() || null
    setBusy(true)
    try {
      if (!certificate) {
        await create.mutateAsync({ certificateName, issuer, file })
        return onSaved('Certificate uploaded. It will be reviewed.')
      }
      const changed = certificateName !== certificate.certificateName || issuer !== (certificate.issuer ?? null)
      if (changed) await update.mutateAsync({ id: certificate.id, patch: { certificateName, issuer } })
      if (file) await replace.mutateAsync({ id: certificate.id, file })
      onSaved(file ? 'Certificate updated with the new file.' : 'Certificate updated.')
    } catch (failure) {
      setError(getTutorProfileErrorMessage(failure, { file: true }))
    } finally {
      setBusy(false)
    }
  }
  return <form noValidate aria-label={certificate ? 'Edit certificate' : 'Add certificate'} aria-busy={busy} onSubmit={submit} className="space-y-4 pt-2">
    <fieldset disabled={busy} className="space-y-4">
      <TextField id="certificate-name" label="Certificate name" required value={values.certificateName} error={errors.certificateName} onChange={event => setValues(current => ({ ...current, certificateName: event.target.value }))} />
      <TextField id="certificate-issuer" label="Issuer (optional)" value={values.issuer} error={errors.issuer} onChange={event => setValues(current => ({ ...current, issuer: event.target.value }))} />
      <div>
        <label htmlFor="certificate-file" className="mb-2 block text-sm font-medium">{certificate ? 'Replace file (optional)' : 'File'}{!certificate && <span className="ml-1 text-red-600">*</span>}</label>
        <input id="certificate-file" type="file" accept={CERTIFICATE_ACCEPT} aria-describedby="certificate-file-hint" aria-invalid={errors.file ? true : undefined} onChange={event => { setFile(event.target.files?.[0] ?? null); setErrors(current => ({ ...current, file: undefined })) }} className="block w-full text-sm text-stone-700 file:mr-3 file:rounded-lg file:border file:border-primary file:bg-white file:px-4 file:py-2 file:text-sm file:font-semibold file:text-primary" />
        <p id="certificate-file-hint" className={`mt-1.5 text-xs ${errors.file ? 'text-red-600' : 'text-neutral-500'}`}>{errors.file || 'PDF, JPG or PNG, up to 10 MB.'}</p>
      </div>
    </fieldset>
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-2 border-t border-stone-200 pt-4">
      <ProfileButton type="submit" variant="solid" disabled={busy}>{busy ? 'Saving…' : certificate ? 'Save certificate' : 'Upload certificate'}</ProfileButton>
      <ProfileButton disabled={busy} onClick={onClose}>Cancel</ProfileButton>
    </div>
  </form>
}
