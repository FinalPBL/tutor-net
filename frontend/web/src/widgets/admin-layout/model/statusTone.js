export const statusTone = status => ({ ACTIVE: 'good', VERIFIED: 'good', PENDING: 'warn', LOCKED: 'warn', HIDDEN: 'warn', INACTIVE: 'neutral', REJECTED: 'bad', DISABLED: 'bad' }[status] ?? 'neutral')
