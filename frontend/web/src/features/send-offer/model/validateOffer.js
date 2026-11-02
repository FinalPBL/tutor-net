const MIN_RATE = 1
const MAX_MESSAGE_LENGTH = 500

export function normalizeProposedRateInput(value) {
  const unformatted = String(value).replaceAll(',', '')
  return /^\d*$/.test(unformatted) ? unformatted : ''
}

export function validateOffer({ proposedRate, message }) {
  const errors = {}
  const amount = Number(proposedRate)

  if (!Number.isFinite(amount) || amount < MIN_RATE) errors.proposedRate = 'Enter a positive proposed rate.'
  if (!message.trim()) errors.message = 'Please add a message.'
  if (message.length > MAX_MESSAGE_LENGTH) errors.message = 'Message must be 500 characters or fewer.'

  return errors
}
