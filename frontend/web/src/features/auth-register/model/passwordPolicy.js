// Client-side mirror of Identity's PasswordPolicy.validateNewPassword (same order):
//   1. reject null/undefined
//   2. reject lone (unpaired) UTF-16 surrogates            -> MALFORMED_UNICODE
//   3. reject ISO control characters U+0000–U+001F, U+007F–U+009F (Java isISOControl)
//   4. NFC-normalize
//   5. reject empty / whitespace-only (Java isWhitespace || isSpaceChar)
//   6. require >= 15 Unicode code points (after NFC)
//   7. require <= 72 UTF-8 bytes (after NFC)
// The Backend stays authoritative. The password is sent unchanged (no trim, no
// normalization): Identity normalizes it itself.

export const PASSWORD_MIN_CODE_POINTS = 15
export const PASSWORD_MAX_UTF8_BYTES = 72

export const PASSWORD_ERRORS = Object.freeze({
  NULL: 'NULL',
  MALFORMED_UNICODE: 'MALFORMED_UNICODE',
  CONTROL_CHARACTER: 'CONTROL_CHARACTER',
  WHITESPACE_ONLY: 'WHITESPACE_ONLY',
  TOO_SHORT: 'TOO_SHORT',
  TOO_LONG: 'TOO_LONG',
})

const MESSAGES = Object.freeze({
  NULL: 'Enter a password.',
  MALFORMED_UNICODE: 'Password contains an invalid character.',
  CONTROL_CHARACTER: 'Password must not contain control characters.',
  WHITESPACE_ONLY: 'Password must not be only spaces.',
  TOO_SHORT: `Password must contain at least ${PASSWORD_MIN_CODE_POINTS} characters`,
  TOO_LONG: `Password is too long (maximum ${PASSWORD_MAX_UTF8_BYTES} bytes; some characters use more than one byte)`,
})

const isHigh = unit => unit >= 0xd800 && unit <= 0xdbff
const isLow = unit => unit >= 0xdc00 && unit <= 0xdfff
const isIsoControl = cp => cp <= 0x1f || (cp >= 0x7f && cp <= 0x9f)
// Java Character.isSpaceChar (Zs, Zl, Zp) ∪ isWhitespace; the remaining isWhitespace
// members are ISO controls, already rejected in step 3.
const isJavaWhitespaceOrSpace = ch => {
  const cp = ch.codePointAt(0)
  return (cp >= 0x09 && cp <= 0x0d) || (cp >= 0x1c && cp <= 0x1f) || /^[\p{Zs}\p{Zl}\p{Zp}]$/u.test(ch)
}

function hasLoneSurrogate(value) {
  for (let i = 0; i < value.length; i++) {
    const unit = value.charCodeAt(i)
    if (isHigh(unit)) {
      if (i + 1 >= value.length || !isLow(value.charCodeAt(i + 1))) return true
      i++
    } else if (isLow(unit)) {
      return true
    }
  }
  return false
}

export const countCodePoints = value => [...value].length
export const utf8ByteLength = value => new TextEncoder().encode(value).length

// Returns a PASSWORD_ERRORS code, or null when the password satisfies the policy.
export function checkNewPassword(raw) {
  if (raw === null || raw === undefined) return PASSWORD_ERRORS.NULL
  const value = String(raw)
  if (hasLoneSurrogate(value)) return PASSWORD_ERRORS.MALFORMED_UNICODE
  for (const ch of value) if (isIsoControl(ch.codePointAt(0))) return PASSWORD_ERRORS.CONTROL_CHARACTER
  const normalized = value.normalize('NFC')
  if ([...normalized].every(isJavaWhitespaceOrSpace)) return PASSWORD_ERRORS.WHITESPACE_ONLY
  if (countCodePoints(normalized) < PASSWORD_MIN_CODE_POINTS) return PASSWORD_ERRORS.TOO_SHORT
  if (utf8ByteLength(normalized) > PASSWORD_MAX_UTF8_BYTES) return PASSWORD_ERRORS.TOO_LONG
  return null
}

export function getPasswordErrorMessage(code) {
  return code ? MESSAGES[code] ?? MESSAGES.TOO_SHORT : ''
}
