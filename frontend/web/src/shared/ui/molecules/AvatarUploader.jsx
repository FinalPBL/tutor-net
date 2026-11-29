import { CameraIcon } from '@/shared/ui/icons'
import { useAvatarUploader } from '@/shared/model'

// `serverError` shows a rejection from the Backend under the same control.
export function AvatarUploader({ id, file, onChange, validate, serverError = '', onPendingChange }) {
  const { preview, error: localError, input, handlePhotoChange } = useAvatarUploader(onChange, validate, onPendingChange)
  const error = localError || serverError
  return (
    <div className="mb-5">
      <p className="mb-3 text-sm font-medium">Profile photo <span className="font-normal text-neutral-600">(optional)</span></p>
      <div className="flex items-center gap-4">
        <span className="grid h-18 w-18 shrink-0 place-items-center overflow-hidden rounded-full border border-stone-200 bg-stone-100">
          {preview ? <img src={preview} alt="Profile preview" className="block h-full w-full object-cover" /> : <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" className="h-8 w-8 text-stone-500"><circle cx="12" cy="8" r="4" /><path d="M4 21v-2a8 8 0 0 1 16 0v2" /></svg>}
        </span>
        <div className="flex min-w-0 flex-col items-start">
          <p className="text-sm font-medium leading-5 text-stone-800">Add a profile picture</p>
          <p className="mt-0.5 whitespace-nowrap text-xs leading-4 text-neutral-500">JPG or PNG · Max 5 MB</p>
          <button type="button" aria-label={file ? 'Change profile photo' : 'Choose profile photo'} onClick={() => input.current?.click()} className="mt-1 inline-flex min-h-8 items-center gap-1.5 rounded text-xs font-semibold text-primary underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><CameraIcon size="small" />{file ? 'Change photo' : 'Choose photo'}</button>
        </div>
      </div>
      <input ref={input} id={id} aria-invalid={error ? true : undefined} aria-describedby={error ? `${id}-error` : undefined} type="file" accept="image/png,image/jpeg" onChange={handlePhotoChange} className="hidden" />
      {error && <p id={`${id}-error`} role="alert" className="mt-2 text-sm text-red-600">{error}</p>}
    </div>
  )
}
