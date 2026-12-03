export const timeOf = ms => (ms ? new Date(ms).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '')
export const dayOf = ms => (ms ? new Date(ms).toLocaleDateString([], { day: 'numeric', month: 'short', year: 'numeric' }) : '')
export const listTime = ms => (!ms ? '' : new Date(ms).toDateString() === new Date().toDateString() ? timeOf(ms) : new Date(ms).toLocaleDateString([], { day: 'numeric', month: 'short' }))
export const iso = ms => (ms ? new Date(ms).toISOString() : undefined)
