// Field validation that mirrors the Profile Service validators (OpenAPI v0.2.0 + CommandParser,
// MergePatch, Fields, FileValidation). Lengths are Unicode code points after trimming, as on
// the Backend. Rules marked "UI" are existing UI constraints, not contract rules (see docs).
// Nothing here adds a business rule the contract does not have.

export const PROFILE_RULES = Object.freeze({
  fullName: { max: 150, required: true },
  bio: { max: 500, uiLimit: true }, // contract: unbounded (BACKEND_CONTRACT_GAP); 500 is the existing UI limit
  currentGrade: { max: 50 },
  institutionName: { max: 255, required: true },
  degree: { max: 150 },
  fieldOfStudy: { max: 255 },
  description: {}, // contract: unbounded (BACKEND_CONTRACT_GAP)
  year: { min: 1, max: 9999 },
  avatar: { maxBytes: 5 * 1024 * 1024, maxPixels: 25_000_000, types: ['image/png', 'image/jpeg'] },
})

export const codePoints = value => [...(value ?? '')].length

const MESSAGES = {
  required: label => `Enter your ${label}.`,
  tooLong: (label, max) => `${label} can be at most ${max} characters.`,
  year: label => `${label} must be a whole number from 1 to 9999.`,
  yearOrder: () => 'End year cannot be before start year.',
  choice: label => `Choose ${label} from the list.`,
}

// Text: trimmed; blank counts as empty (sent as null when optional, rejected when required).
export function textError(value, { label, required = false, max } = {}) {
  const trimmed = (value ?? '').trim()
  if (!trimmed) return required ? MESSAGES.required(label.toLowerCase()) : ''
  if (max && codePoints(trimmed) > max) return MESSAGES.tooLong(label, max)
  return ''
}

// Year from an <input type="number">: '' is "not set"; `badInput` is what the browser reports
// for text it could not parse (its value is '' then, which must not silently become null).
export function yearError(value, { label, badInput = false } = {}) {
  if (badInput) return MESSAGES.year(label)
  const text = String(value ?? '').trim()
  if (!text) return ''
  const year = Number(text)
  if (!/^\d+$/.test(text) || !Number.isInteger(year) || year < PROFILE_RULES.year.min || year > PROFILE_RULES.year.max) return MESSAGES.year(label)
  return ''
}

const pruned = errors => Object.fromEntries(Object.entries(errors).filter(([, message]) => message))

export function validatePersonalFields(values, { locationIds } = {}) {
  return pruned({
    fullName: textError(values.fullName, { label: 'Full name', required: true, max: PROFILE_RULES.fullName.max }),
    bio: textError(values.bio, { label: 'About me', max: PROFILE_RULES.bio.max }),
    locationId: values.locationId && locationIds && !locationIds.includes(values.locationId) ? MESSAGES.choice('a location') : '',
  })
}

// Grade is required (a learner completion field); location is optional, as in the contract.
export function validateLearnerFields(values, { gradeIds, locationIds } = {}) {
  return pruned({
    grade: !values.grade ? 'Please select your current grade or level.' : gradeIds && !gradeIds.includes(values.grade) ? MESSAGES.choice('a grade') : '',
    location: values.location && locationIds && !locationIds.includes(values.location) ? MESSAGES.choice('a location') : '',
  })
}

export function validateEducationFields(values, { badInput = {} } = {}) {
  const errors = {
    institutionName: textError(values.institutionName, { label: 'School or institution', required: true, max: PROFILE_RULES.institutionName.max }),
    degree: textError(values.degree, { label: 'Degree', max: PROFILE_RULES.degree.max }),
    fieldOfStudy: textError(values.fieldOfStudy, { label: 'Field of study', max: PROFILE_RULES.fieldOfStudy.max }),
    startYear: yearError(values.startYear, { label: 'Start year', badInput: badInput.startYear }),
    endYear: yearError(values.endYear, { label: 'End year', badInput: badInput.endYear }),
  }
  if (!errors.startYear && !errors.endYear && String(values.startYear ?? '').trim() && String(values.endYear ?? '').trim() && Number(values.endYear) < Number(values.startYear)) errors.endYear = MESSAGES.yearOrder()
  return pruned(errors)
}

// Backend field errors (`fieldErrors[].field`) → form field keys.
const SERVER_FIELDS = { 'learner.currentGrade': 'grade', currentGrade: 'grade', locationId: 'locationId', file: 'photo' }
export function serverFieldErrors(fieldErrors, { aliases = {} } = {}) {
  const map = { ...SERVER_FIELDS, ...aliases }
  return Object.fromEntries(fieldErrors.map(item => [map[item.field] ?? item.field, item.message]))
}

// Avatar: same checks as FileValidation (non-empty, ≤ 5 MiB, PNG/JPEG signature that matches
// the declared type, decodable, ≤ 25 megapixels). Returns '' when the Backend would accept it.
const AVATAR_MESSAGE = 'Please choose a JPG or PNG image up to 5 MB.'
export function avatarSignatureType(bytes) {
  if (bytes.length > 8 && bytes[0] === 137 && bytes[1] === 80 && bytes[2] === 78 && bytes[3] === 71) return 'image/png'
  if (bytes.length > 3 && bytes[0] === 255 && bytes[1] === 216 && bytes[2] === 255) return 'image/jpeg'
  return null
}
export async function avatarFileError(file, { decode = decodeImageSize } = {}) {
  if (!file || file.size === 0 || file.size > PROFILE_RULES.avatar.maxBytes || !PROFILE_RULES.avatar.types.includes(file.type)) return AVATAR_MESSAGE
  const signature = avatarSignatureType(new Uint8Array(await file.slice(0, 16).arrayBuffer()))
  if (!signature) return AVATAR_MESSAGE
  if (signature !== file.type) return `This file is a ${signature === 'image/png' ? 'PNG' : 'JPG'} image saved with a different extension. Rename it or choose another photo.`
  // `undefined`: this browser cannot decode here, so the Backend decides; `null`: decoding failed.
  const size = await decode(file).catch(() => null)
  if (size === null) return 'This image cannot be read. Please choose another JPG or PNG photo.'
  if (size && size.width * size.height > PROFILE_RULES.avatar.maxPixels) return 'This image is larger than 25 megapixels. Please choose a smaller photo.'
  return ''
}
async function decodeImageSize(file) {
  if (typeof createImageBitmap === 'function') {
    const bitmap = await createImageBitmap(file)
    const size = { width: bitmap.width, height: bitmap.height }
    bitmap.close?.()
    return size
  }
  return undefined
}
