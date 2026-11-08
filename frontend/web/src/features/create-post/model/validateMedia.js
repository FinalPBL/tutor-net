import { MEDIA_RULES, MEDIA_KINDS } from '@/features/create-post/model/constants'

export function validateMedia(files, kind, existingCount = 0) {
  const rule = MEDIA_RULES[kind]
  let count = existingCount
  return Array.from(files, file => {
    let error = ''
    if (!rule.types.includes(file.type)) error = kind === MEDIA_KINDS.PHOTO ? 'Use JPEG, PNG or WebP images.' : 'Use PDF documents only.'
    else if (file.size > rule.maxSize) error = 'Maximum file size is ' + rule.sizeLabel + '.'
    else if (count >= rule.maxCount) error = 'Choose up to ' + rule.maxCount + ' files.'
    if (!error) count++
    return { file, error }
  })
}
