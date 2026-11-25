import { useState } from 'react'
import { omitOptionalFields, SKIP_OPTIONAL_ACTION } from '@/shared/model/formSubmission.js'

export function useFormSubmission({ values, validate, optionalFields, onSuccess }) {
  const [error, setError] = useState('')
  function submit(skipOptional) {
    const validationError = validate(values)
    setError(validationError)
    if (validationError) return
    const submittedValues = skipOptional ? omitOptionalFields(values, optionalFields) : values
    onSuccess?.(submittedValues)
  }
  function handleSkip() {
    submit(true)
  }
  function handleSubmit(event) {
    event.preventDefault()
    if (event.nativeEvent.submitter?.value === SKIP_OPTIONAL_ACTION) {
      handleSkip()
      return
    }
    submit(false)
  }
  return { error, handleSubmit, handleSkip }
}
