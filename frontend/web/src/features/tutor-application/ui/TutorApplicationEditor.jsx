import { useRef, useState } from 'react'
import { profileApi, profileKeys, getProfileErrorMessage } from '@/entities/profile'
import { tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { Card, PillButton } from '@/shared/ui'

const fieldClass = 'mt-1 block w-full rounded-lg border border-stone-300 px-3 py-2'

export function TutorApplicationEditor({ profile }) {
  const [certificate, setCertificate] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [saving, setSaving] = useState(false)
  const inFlight = useRef(false)
  const certificateInput = useRef(null)
  const isRejected = profile.tutor?.verificationStatus === 'REJECTED'

  async function save(event) {
    event.preventDefault()
    if (inFlight.current) return
    const form = new FormData(event.currentTarget)
    const submit = event.nativeEvent.submitter?.value === 'submit'
    const fullName = form.get('fullName').trim()
    const certificateName = (form.get('certificateName') ?? '').trim()
    if (!fullName || (certificate && !certificateName)) {
      setError(certificate && !certificateName ? 'Enter a certificate name.' : 'Enter your full name.')
      return
    }
    const epoch = tokenStore.epoch
    const sameSession = () => tokenStore.epoch === epoch
    const key = profileKeys.me(profile.userId)
    inFlight.current = true
    setSaving(true)
    setError('')
    setNotice('')
    try {
      const saved = await profileApi.updateMyProfile({
        fullName,
        bio: form.get('bio').trim() || null,
        tutor: { experienceYears: Number(form.get('years')), teachingMode: form.get('mode') },
      })
      if (!sameSession()) return
      queryClient.setQueryData(key, saved)
      if (certificate) {
        await profileApi.uploadTutorCertificate(certificate, certificateName)
        if (!sameSession()) return
        if (certificateInput.current) certificateInput.current.value = ''
        setCertificate(null)
      }
      if (submit) {
        const { verificationStatus } = await profileApi.submitTutorApplication()
        if (!sameSession()) return
        queryClient.setQueryData(key, current => ({ ...current, tutor: { ...current.tutor, verificationStatus } }))
      } else {
        setNotice('Draft saved.')
      }
      await queryClient.invalidateQueries({ queryKey: key })
    } catch (failure) {
      if (sameSession()) setError(getProfileErrorMessage(failure))
    } finally {
      inFlight.current = false
      setSaving(false)
    }
  }

  return <Card>
    <h2 className="text-xl font-semibold">{isRejected ? 'Application Rejected' : 'Become a Tutor'}</h2>
    <p className="my-3 text-sm text-stone-600">{isRejected
      ? 'Update your teaching information before submitting it again.'
      : 'Add your teaching details and submit them for review. Certificates are optional.'}</p>
    <form onSubmit={save} className="grid gap-4">
      <fieldset disabled={saving} className="grid gap-4">
        <label>Full name<input className={fieldClass} name="fullName" required maxLength={150} defaultValue={profile.fullName ?? ''} /></label>
        <label>Introduction<textarea className={fieldClass} name="bio" rows={3} defaultValue={profile.bio ?? ''} /></label>
        <div className="grid gap-4 sm:grid-cols-2">
          <label>Years of experience<input className={fieldClass} name="years" type="number" min="0" step="1" required defaultValue={profile.tutor?.experienceYears ?? ''} /></label>
          <label>Teaching mode<select className={fieldClass} name="mode" required defaultValue={profile.tutor?.teachingMode ?? ''}>
            <option value="" disabled>Select teaching mode</option><option value="ONLINE">Online</option>
            <option value="OFFLINE">In person</option><option value="BOTH">Online and in person</option>
          </select></label>
        </div>
        {profile.tutor?.certificates?.length > 0 && <ul className="text-sm text-stone-600">
          {profile.tutor.certificates.map(item => <li key={item.id}>{item.certificateName}</li>)}
        </ul>}
        <label>Certificate file<input className={fieldClass} ref={certificateInput} type="file" accept="application/pdf,image/jpeg,image/png"
          onChange={event => setCertificate(event.target.files[0] ?? null)} /></label>
        {certificate && <label>Certificate name<input className={fieldClass} name="certificateName" required maxLength={255} /></label>}
      </fieldset>
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
      {notice && <p role="status" className="text-sm text-primary">{notice}</p>}
      <div className="flex flex-wrap gap-3">
        <PillButton type="submit" value="draft" disabled={saving}>Save draft</PillButton>
        <PillButton type="submit" value="submit" variant="solid" disabled={saving}>{isRejected ? 'Resubmit for review' : 'Submit for review'}</PillButton>
      </div>
    </form>
  </Card>
}
