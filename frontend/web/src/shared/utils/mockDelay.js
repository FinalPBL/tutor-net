// Mock transport timing only; no network request.
export const mockDelay = milliseconds => new Promise(resolve => setTimeout(resolve, milliseconds))
