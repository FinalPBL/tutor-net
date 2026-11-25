export const SKIP_OPTIONAL_ACTION = 'skip-optional'

export function omitOptionalFields(values, optionalFields) {
  return Object.fromEntries(Object.entries(values).filter(([field]) => !optionalFields.includes(field)))
}

export function toggleSelection(values, value) {
  if (values.includes(value)) return values.filter(item => item !== value)
  return [...values, value]
}
