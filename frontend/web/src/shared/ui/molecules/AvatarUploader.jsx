import { useAvatarUploader } from '@/shared/model'

export function AvatarUploader({ id, file, onChange }) {
  const { preview, error, input, handlePhotoChange } = useAvatarUploader(onChange)
  return (
    <div className="mb-6">
      <p className="mb-3 text-sm font-medium">Profile photo <span className="font-normal text-neutral-600">(optional)</span></p>
      <div className="flex items-center gap-5">
        <button type="button" aria-label="Upload profile photo" onClick={() => input.current?.click()} className="relative shrink-0 rounded-full focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-primary">
          <span className="grid size-20 overflow-hidden rounded-full border border-neutral-300 bg-neutral-100 place-items-center">
            {preview ? <img src={preview} alt="Profile preview" className="size-full object-cover" /> : <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" className="size-9 text-neutral-600"><circle cx="12" cy="8" r="4" /><path d="M4 21v-2a8 8 0 0 1 16 0v2" /></svg>}
          </span>
          <span className="absolute -bottom-1 -right-1 grid size-8 rounded-full border-2 border-white bg-primary text-white place-items-center"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="size-4"><path d="M3 7h4l2-3h6l2 3h4v13H3Z" /><circle cx="12" cy="13" r="4" /></svg></span>
        </button>
        <div><button type="button" onClick={() => input.current?.click()} className="rounded-lg border border-neutral-400 px-4 py-2 text-sm font-medium hover:border-primary">{file ? 'Change photo' : 'Upload photo'}</button><p className="mt-2 text-xs text-neutral-600">JPG or PNG · Max 5 MB. You can change this later.</p></div>
      </div>
      <input ref={input} id={id} type="file" accept="image/png,image/jpeg" onChange={handlePhotoChange} className="hidden" />
      {error && <p role="alert" className="mt-2 text-sm text-red-600">{error}</p>}
    </div>
  )
}
