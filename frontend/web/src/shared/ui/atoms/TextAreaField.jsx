export function TextAreaField({ id, label, required, inputClassName = '', ...props }) {
  return <div><label htmlFor={id} className="mb-2 block text-sm font-medium">{label}{required && <span className="ml-1 text-red-600">*</span>}</label><textarea id={id} required={required} {...props} className={`w-full resize-none rounded-lg border border-neutral-400 bg-white px-3.5 py-3 text-sm placeholder:text-neutral-600 focus:outline-none focus:ring-2 focus:ring-primary ${inputClassName}`} /></div>
}
