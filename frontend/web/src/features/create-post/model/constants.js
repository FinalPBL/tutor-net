export const POST_MAX_LENGTH = 1000
export const POST_VISIBILITY = Object.freeze({ PUBLIC: 'PUBLIC', CONNECTIONS: 'CONNECTIONS' })
export const MEDIA_KINDS = Object.freeze({ PHOTO: 'photo', DOCUMENT: 'document' })
export const MEDIA_STATUS = Object.freeze({ UPLOADING: 'uploading', READY: 'ready', ERROR: 'error' })
const MB = 1024 * 1024
export const MEDIA_RULES = Object.freeze({
  // Social Content accepts one image per post: JPEG, PNG or WebP, at most 10 MB.
  [MEDIA_KINDS.PHOTO]: { types: ['image/jpeg', 'image/png', 'image/webp'], maxCount: 1, maxSize: 10 * MB, sizeLabel: '10 MB', accept: 'image/jpeg,image/png,image/webp' },
  // Not supported by Social Content (no document attachments): the picker is shown disabled.
  [MEDIA_KINDS.DOCUMENT]: { types: ['application/pdf'], maxCount: 3, maxSize: 10 * MB, sizeLabel: '10 MB', accept: 'application/pdf' },
})
export const MOCK_UPLOAD_PROGRESS = [20, 60, 100]
export const MOCK_UPLOAD_STEP_MS = 120
export const MOCK_POST_DELAY_MS = 200
export const COMPOSER_ACTIONS = Object.freeze({ EXPAND: 'expand', CHANGE: 'change', CANCEL: 'cancel', KEEP: 'keep', DISCARD: 'discard', POSTED: 'posted' })
export const INITIAL_COMPOSER_STATE = Object.freeze({ expanded: false, content: '', confirmDiscard: false })
